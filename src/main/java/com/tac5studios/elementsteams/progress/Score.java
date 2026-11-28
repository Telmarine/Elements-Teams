package com.tac5studios.elementsteams.progress;

import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Team score: points for killing players of other teams (and hostile mobs if set), points lost on death.
 * Killing the same player again within same_victim_minutes gives nothing, so kills can't be farmed.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class Score {

    /** killer -> (victim -> last time points were given). Not saved. */
    private static final Map<UUID, Map<UUID, Long>> LAST_KILL = new HashMap<>();
    private static int timer;

    private Score() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.SCORE);
    }

    @SubscribeEvent
    @SuppressWarnings("resource") // the level belongs to the server
    public static void onDeath(LivingDeathEvent e) {
        if (!on() || e.getEntity().level().isClientSide()) return;
        ServerPlayer killer = e.getSource().getEntity() instanceof ServerPlayer p ? p : null;
        Team kt = killer == null ? null : TeamStore.of(killer.getUUID());

        if (e.getEntity() instanceof ServerPlayer victim) {
            if (killer == victim) killer = null;
            Team vt = TeamStore.of(victim.getUUID());
            boolean pvp = killer != null && (vt == null || kt == null || (kt != vt && !kt.allies.contains(vt.id)));
            if (vt != null && (pvp || (!Settings.deathByPlayerOnly() && killer == null))) add(vt, -Settings.deathPoints());
            if (pvp && kt != null && fresh(killer.getUUID(), victim.getUUID())) add(kt, Settings.playerKillPoints());
        } else if (kt != null && e.getEntity() instanceof Enemy) {
            add(kt, Settings.hostileKillPoints());
        }
    }

    private static boolean fresh(UUID killer, UUID victim) {
        long now = System.currentTimeMillis();
        long gap = Settings.sameVictimMinutes() * 60_000L;
        Map<UUID, Long> m = LAST_KILL.computeIfAbsent(killer, k -> new HashMap<>());
        Long last = m.get(victim);
        if (last != null && now - last < gap) return false;
        m.put(victim, now);
        return true;
    }

    /** Adds (or with a negative amount takes away) score. Score never goes below 0. */
    public static void add(Team t, long amount) {
        if (t == null || amount == 0) return;
        t.score = Math.max(0, t.score + amount);
        TeamStore.markDirty();
        Levels.check(t);
    }

    public static void set(Team t, long amount) {
        t.score = Math.max(0, amount);
        TeamStore.markDirty();
        Levels.check(t);
    }

    /** Teams from highest score down. */
    public static List<Team> top() {
        List<Team> out = new ArrayList<>(TeamStore.all());
        out.sort(Comparator.<Team>comparingLong(t -> t.score).reversed().thenComparing(t -> t.name.toLowerCase(java.util.Locale.ROOT)));
        return out;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (++timer < 1200) return;
        timer = 0;
        Levels.checkAll();
        long cut = System.currentTimeMillis() - Settings.sameVictimMinutes() * 60_000L;
        LAST_KILL.values().forEach(m -> m.values().removeIf(t -> t < cut));
        LAST_KILL.values().removeIf(Map::isEmpty);
    }
}
