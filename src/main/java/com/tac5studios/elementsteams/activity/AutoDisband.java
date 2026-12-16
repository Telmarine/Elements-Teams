package com.tac5studios.elementsteams.activity;

import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.team.Member;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Keeps each member's last-seen time, and (when switched on) disbands teams whose members have all been
 * offline for auto_disband.days. Disbanding works as normal: bank refunds, team claims removed, chest to the leader.
 * Members who were never seen since this was added count from the first time the server starts with it.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class AutoDisband {

    private static int timer;

    private AutoDisband() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        seen(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        seen(e.getEntity().getUUID());
    }

    private static void seen(java.util.UUID player) {
        Team t = TeamStore.of(player);
        if (t == null) return;
        Member m = t.members.get(player);
        if (m == null) return;
        m.lastSeen = System.currentTimeMillis();
        TeamStore.markDirty();
    }

    /** Last time anyone in the team was online (online members count as now). */
    public static long lastActive(Team t) {
        long now = System.currentTimeMillis(), last = 0;
        boolean changed = false;
        for (var en : t.members.entrySet()) {
            if (TeamService.online(en.getKey()) != null) return now;
            Member m = en.getValue();
            if (m.lastSeen == 0) {
                m.lastSeen = now; // not seen since this was added: start counting today
                changed = true;
            }
            last = Math.max(last, m.lastSeen);
        }
        if (changed) TeamStore.markDirty();
        return last;
    }

    /** Checks once an hour (and a minute after start). */
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (++timer < 72_000 && timer != 1_200) return;
        if (timer >= 72_000) timer = 0;
        if (!Features.on(Features.TEAMS, Features.AUTO_DISBAND) || !TeamStore.loaded()) return;
        long cut = System.currentTimeMillis() - Settings.disbandDays() * 86_400_000L;
        List<String> exempt = new ArrayList<>();
        for (String s : Settings.disbandExempt()) exempt.add(s.toLowerCase(Locale.ROOT));
        for (Team t : new ArrayList<>(TeamStore.all())) {
            if (exempt.contains(t.name.toLowerCase(Locale.ROOT))) continue;
            if (lastActive(t) >= cut) continue;
            TeamService.disband(t, null, "inactive for " + Settings.disbandDays() + " days", "auto_disbanded");
        }
    }
}
