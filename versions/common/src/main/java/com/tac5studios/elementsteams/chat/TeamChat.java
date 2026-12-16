package com.tac5studios.elementsteams.chat;

import com.tac5studios.elementsteams.util.Players;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.util.Text;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Team chat (/tc) and ally chat (/ac). With Elements: Nexus installed, Nexus formats and sends the message
 * (its chat filter and mutes apply, never to Discord); without it Teams sends it itself.
 * /tc or /ac on its own switches all of a player's chat to that channel until they switch back.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class TeamChat {

    public static final String TEAM = "team", ALLY = "ally";

    private static final Map<UUID, String> TOGGLED = new ConcurrentHashMap<>();
    private static Method nexusSend;
    private static boolean nexusTried;

    private TeamChat() {}

    public static String channel(UUID player) {
        return TOGGLED.getOrDefault(player, "");
    }

    public static void clear(UUID player) {
        TOGGLED.remove(player);
    }

    /** Switches toggled chat. Returns the channel now on ("" = public chat). */
    public static String toggle(UUID player, String channel) {
        if (channel.equals(TOGGLED.get(player))) {
            TOGGLED.remove(player);
            return "";
        }
        TOGGLED.put(player, channel);
        return channel;
    }

    /** Who gets a message in a channel: online members, plus allied teams' members for ally chat. */
    public static List<UUID> recipients(UUID player, String channel) {
        Team t = TeamStore.of(player);
        if (t == null) return List.of();
        Set<UUID> out = new LinkedHashSet<>(t.members.keySet());
        if (ALLY.equals(channel) && Features.on(Features.ALLIES)) {
            for (UUID a : t.allies) {
                Team at = TeamStore.get(a);
                if (at != null) out.addAll(at.members.keySet());
            }
        }
        List<UUID> online = new ArrayList<>();
        for (UUID u : out) if (TeamService.online(u) != null) online.add(u);
        return online;
    }

    public static boolean channelOn(String channel) {
        if (!Features.on(Features.CHAT)) return false;
        return TEAM.equals(channel) ? Features.on(Features.TEAM_CHAT) : Features.on(Features.ALLY_CHAT) && Features.on(Features.ALLIES);
    }

    /** Sends one message. Returns a messages.toml error key, or null when sent. */
    @SuppressWarnings("resource") // the server belongs to Minecraft and is never closed here
    public static String send(ServerPlayer from, String channel, String message) {
        Team t = TeamStore.of(from.getUUID());
        if (t == null) return "error.not_in_team";
        if (!channelOn(channel)) return "error.feature_off";
        if (message.isBlank()) return null;
        if (sendThroughNexus(from, channel, message)) return null;

        String format = TEAM.equals(channel) ? Settings.teamFormat() : Settings.allyFormat();
        Component out;
        int at = format.indexOf("{message}");
        if (at < 0) {
            out = Text.color(format.replace("{player}", from.getName().getString()).replace("{team}", t.coloredTag()));
        } else {
            String head = format.substring(0, at).replace("{player}", from.getName().getString()).replace("{team}", t.coloredTag());
            String tail = format.substring(at + "{message}".length()).replace("{player}", from.getName().getString()).replace("{team}", t.coloredTag());
            out = Text.color(head).append(Component.literal(message)).append(Text.color(tail));
        }
        for (UUID u : recipients(from.getUUID(), channel)) {
            ServerPlayer p = TeamService.online(u);
            if (p != null) p.sendSystemMessage(out);
        }
        Players.server(from).sendSystemMessage(Component.literal("[" + channel + ":" + t.name + "] ").append(out));
        return null;
    }

    /** Elements: Nexus 1.0.6+: chat/TeamChat.send(ServerPlayer, String channel, String message). */
    private static boolean sendThroughNexus(ServerPlayer from, String channel, String message) {
        if (!nexusTried) {
            nexusTried = true;
            if (ModList.get().isLoaded("elements_nexus")) {
                try {
                    nexusSend = Class.forName("com.tac5studios.elementsnexus.chat.TeamChat")
                            .getMethod("send", ServerPlayer.class, String.class, String.class);
                    ElementsTeams.LOGGER.info("[Teams] Team chat goes through Elements: Nexus.");
                } catch (ReflectiveOperationException | LinkageError ex) {
                    nexusSend = null;
                }
            }
        }
        if (nexusSend == null) return false;
        try {
            return (boolean) nexusSend.invoke(null, from, channel, message);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    /** Toggled chat: the message goes to the team or allies instead of public chat. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    @SuppressWarnings("resource") // the server belongs to Minecraft and is never closed here
    public static void onChat(ServerChatEvent e) {
        ServerPlayer p = e.getPlayer();
        String ch = channel(p.getUUID());
        if (ch.isEmpty()) return;
        if (!Features.on(Features.CHAT_TOGGLE) || !channelOn(ch) || TeamStore.of(p.getUUID()) == null) {
            TOGGLED.remove(p.getUUID());
            return;
        }
        e.setCanceled(true);
        String raw = e.getRawText();
        Players.server(p).execute(() -> {
            String err = send(p, ch, raw);
            if (err != null) Msg.send(p, err);
        });
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        TOGGLED.remove(e.getEntity().getUUID());
    }
}
