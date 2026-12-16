package com.tac5studios.elementsteams.glow;

import com.tac5studios.elementsteams.util.Players;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamStore;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Team glow: each member sees their teammates (and allies, if switched on) with the glowing outline.
 * Nobody else sees it, and the server's own entity data never changes: the glow bit is added to the
 * entity data packets on their way to each member. Never uses scoreboard teams, so the outline is white.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class TeamGlow {

    private static final String HANDLER = "elements_teams_glow";
    private static final byte GLOW_BIT = 0x40;

    /** viewer -> entity ids that glow for them. Written on the server thread, read on network threads. */
    private static final Map<UUID, Set<Integer>> GLOWING = new ConcurrentHashMap<>();
    /** Players who switched glow off for themselves (not saved: back on after a restart). */
    private static final Set<UUID> OFF = ConcurrentHashMap.newKeySet();
    private static int timer;

    private TeamGlow() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.GLOW);
    }

    /** Switches glow for this player. Returns true when it's now on. */
    public static boolean toggle(UUID player) {
        if (OFF.remove(player)) return true;
        OFF.add(player);
        return false;
    }

    public static boolean isOn(UUID player) {
        return !OFF.contains(player);
    }

    @SubscribeEvent
    @SuppressWarnings("resource") // the event loop belongs to the connection and is never closed here
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        try {
            Channel ch = p.connection.getConnection().channel();
            UUID viewer = p.getUUID();
            ch.eventLoop().execute(() -> {
                ChannelPipeline pipe = ch.pipeline();
                if (pipe.get(HANDLER) != null) return;
                if (pipe.get("encoder") != null) pipe.addAfter("encoder", HANDLER, new Handler(viewer));
                else if (pipe.get("packet_handler") != null) pipe.addBefore("packet_handler", HANDLER, new Handler(viewer));
            });
        } catch (RuntimeException ex) {
            ElementsTeams.LOGGER.warn("[Teams] Team glow couldn't attach to {}: {}", p.getName().getString(), ex.toString());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        GLOWING.remove(e.getEntity().getUUID());
    }

    /** Once a second: work out who glows for whom and send the changes (and a refresh, since players move in and out of range). */
    @SubscribeEvent
    @SuppressWarnings("resource") // the level belongs to the server
    public static void onTick(ServerTickEvent.Post e) {
        if (++timer < 20) return;
        timer = 0;
        boolean on = on();
        double range = Settings.glowRange();
        for (ServerPlayer viewer : e.getServer().getPlayerList().getPlayers()) {
            Set<Integer> now = new HashSet<>();
            List<ServerPlayer> targets = new ArrayList<>();
            Team t = on && isOn(viewer.getUUID()) ? TeamStore.of(viewer.getUUID()) : null;
            if (t != null) {
                for (ServerPlayer other : Players.level(viewer).players()) {
                    if (other == viewer || other.isSpectator() || other.distanceToSqr(viewer) > range * range) continue;
                    Team ot = TeamStore.of(other.getUUID());
                    if (ot == null) continue;
                    if (ot == t || (Features.on(Features.GLOW_ALLIES) && Features.on(Features.ALLIES) && t.allies.contains(ot.id))) {
                        now.add(other.getId());
                        targets.add(other);
                    }
                }
            }
            Set<Integer> before = GLOWING.getOrDefault(viewer.getUUID(), Set.of());
            GLOWING.put(viewer.getUUID(), now);
            // Glow on (or refresh) for everyone who should glow.
            for (ServerPlayer other : targets) viewer.connection.send(flags(other));
            // Glow off for those who just stopped: their real flags, which the handler now leaves alone.
            for (int id : before) {
                if (now.contains(id)) continue;
                var ent = Players.level(viewer).getEntity(id);
                if (ent instanceof ServerPlayer other) viewer.connection.send(flags(other));
            }
        }
    }

    /** A packet with the player's real shared flags (the handler adds the glow bit where it belongs). */
    private static ClientboundSetEntityDataPacket flags(ServerPlayer p) {
        byte b = 0;
        if (p.isOnFire()) b |= 0x01;
        if (p.isShiftKeyDown()) b |= 0x02;
        if (p.isSprinting()) b |= 0x08;
        if (p.isSwimming()) b |= 0x10;
        if (p.isInvisible()) b |= 0x20;
        if (p.hasGlowingTag()) b |= GLOW_BIT;
        if (p.isFallFlying()) b |= (byte) 0x80;
        return new ClientboundSetEntityDataPacket(p.getId(), List.of(new SynchedEntityData.DataValue<>(0, EntityDataSerializers.BYTE, b)));
    }

    /** Sits in one player's network pipeline and adds the glow bit to teammates' entity data. */
    private static final class Handler extends ChannelDuplexHandler {
        private final UUID viewer;

        Handler(UUID viewer) {
            this.viewer = viewer;
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            Object out = msg;
            try {
                Set<Integer> ids = GLOWING.get(viewer);
                if (ids != null && !ids.isEmpty()) out = patch(msg, ids);
            } catch (RuntimeException ignored) {
                // never break the connection over a glow
            }
            super.write(ctx, out, promise);
        }

        private static Object patch(Object msg, Set<Integer> ids) {
            if (msg instanceof ClientboundSetEntityDataPacket p) return ids.contains(p.id()) ? glow(p) : p;
            if (msg instanceof ClientboundBundlePacket b) {
                boolean changed = false;
                List<Packet<? super ClientGamePacketListener>> list = new ArrayList<>();
                for (Packet<? super ClientGamePacketListener> sub : b.subPackets()) {
                    if (sub instanceof ClientboundSetEntityDataPacket p && ids.contains(p.id())) {
                        list.add(glow(p));
                        changed = true;
                    } else {
                        list.add(sub);
                    }
                }
                return changed ? new ClientboundBundlePacket(list) : b;
            }
            return msg;
        }

        private static ClientboundSetEntityDataPacket glow(ClientboundSetEntityDataPacket p) {
            List<SynchedEntityData.DataValue<?>> values = new ArrayList<>(p.packedItems().size());
            boolean found = false;
            for (SynchedEntityData.DataValue<?> v : p.packedItems()) {
                if (v.id() == 0 && v.value() instanceof Byte flags) {
                    values.add(new SynchedEntityData.DataValue<>(0, EntityDataSerializers.BYTE, (byte) (flags | GLOW_BIT)));
                    found = true;
                } else {
                    values.add(v);
                }
            }
            return found ? new ClientboundSetEntityDataPacket(p.id(), values) : p;
        }
    }
}
