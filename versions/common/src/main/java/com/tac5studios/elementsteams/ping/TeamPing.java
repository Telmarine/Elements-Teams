package com.tac5studios.elementsteams.ping;

import com.tac5studios.elementsteams.compat.V;
import com.tac5studios.elementsteams.util.Players;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * /team ping: marks the block the player is looking at (or where they stand) for their team.
 * Teammates in the same dimension get a chat line with the spot and distance, a sound, and a
 * particle beam only they can see for beam_seconds.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class TeamPing {

    private record Beam(ServerLevel level, Vec3 at, Set<UUID> viewers, long until) {}

    private static final List<Beam> BEAMS = new ArrayList<>();
    private static final Map<UUID, Long> LAST = new HashMap<>();
    private static int timer;

    private TeamPing() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.PING);
    }

    /** Returns a messages.toml error key, "" when the player was already told, or null when sent. */
    @SuppressWarnings("resource") // the level belongs to the server
    public static String ping(ServerPlayer p, String note) {
        if (!on()) return "error.feature_off";
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        long now = System.currentTimeMillis();
        Long last = LAST.get(p.getUUID());
        long wait = Settings.pingCooldown() * 1000L - (last == null ? Long.MAX_VALUE / 2 : now - last);
        if (wait > 0) {
            Msg.send(p, "ping.cooldown", "seconds", (wait + 999) / 1000);
            return "";
        }
        LAST.put(p.getUUID(), now);

        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(Settings.pingRange()));
        BlockHitResult hit = Players.level(p).clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        Vec3 at = hit.getType() == HitResult.Type.MISS ? p.position() : Vec3.atCenterOf(hit.getBlockPos()).add(0, 0.5, 0);

        Set<UUID> viewers = new LinkedHashSet<>(t.members.keySet());
        if (Settings.pingAllies() && Features.on(Features.ALLIES)) {
            for (UUID a : t.allies) {
                Team at2 = TeamStore.get(a);
                if (at2 != null) viewers.addAll(at2.members.keySet());
            }
        }
        String coords = (int) Math.floor(at.x) + ", " + (int) Math.floor(at.y) + ", " + (int) Math.floor(at.z);
        String dim = Players.level(p).dimension().location().toString();
        String text = note == null ? "" : note.trim();
        for (UUID u : viewers) {
            ServerPlayer v = TeamService.online(u);
            if (v == null) continue;
            if (Players.level(v) == Players.level(p)) {
                int dist = (int) Math.round(v.position().distanceTo(at));
                Msg.send(v, text.isEmpty() ? "ping.here" : "ping.here_note", "player", p.getName().getString(), "coords", coords, "distance", dist, "note", text);
                V.C.notifySound(v, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8f, 1.4f);
            } else {
                Msg.send(v, text.isEmpty() ? "ping.other_dim" : "ping.other_dim_note", "player", p.getName().getString(), "coords", coords, "dim", dim, "note", text);
            }
        }
        BEAMS.add(new Beam(Players.level(p), at, viewers, now + Settings.pingSeconds() * 1000L));
        return null;
    }

    private static ParticleOptions particle() {
        ResourceLocation id = ResourceLocation.tryParse(Settings.pingParticle());
        var type = id == null ? null : BuiltInRegistries.PARTICLE_TYPE.getValue(id);
        return type instanceof SimpleParticleType s ? s : ParticleTypes.END_ROD;
    }

    /** Draws each beam every half second, for its viewers only. */
    @SubscribeEvent
    @SuppressWarnings("resource") // levels belong to the server and are never closed here
    public static void onTick(ServerTickEvent.Post e) {
        if (BEAMS.isEmpty() || ++timer < 10) return;
        timer = 0;
        long now = System.currentTimeMillis();
        ParticleOptions particle = particle();
        for (Iterator<Beam> it = BEAMS.iterator(); it.hasNext(); ) {
            Beam b = it.next();
            if (now > b.until()) {
                it.remove();
                continue;
            }
            for (UUID u : b.viewers()) {
                ServerPlayer v = TeamService.online(u);
                if (v == null || Players.level(v) != b.level()) continue;
                for (int y = 0; y < 24; y++) {
                    V.C.particles(b.level(), v, particle, b.at().x, b.at().y + y * 0.75, b.at().z, 2, 0.05, 0.2, 0.05, 0.0);
                }
            }
        }
        LAST.values().removeIf(t -> now - t > 600_000L);
    }
}
