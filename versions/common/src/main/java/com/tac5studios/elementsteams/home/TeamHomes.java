package com.tac5studios.elementsteams.home;

import com.tac5studios.elementsteams.util.Players;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.progress.Levels;
import com.tac5studios.elementsteams.team.Spot;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Team home and warps. Teleports wait warmup_seconds standing still (moving or taking damage cancels),
 * then the player waits cooldown_seconds before the next one.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class TeamHomes {

    /** A teleport waiting for its warmup. */
    private record Pending(Spot to, String label, Vec3 from, long at) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    private TeamHomes() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.HOME);
    }

    public static boolean warpsOn() {
        return on() && Features.on(Features.WARPS);
    }

    public static int maxWarps(Team t) {
        return Settings.baseWarps() + Levels.extraWarps(t);
    }

    private static String check(ServerPlayer p, Team t, TeamPerm perm) {
        if (!on()) return "error.feature_off";
        if (!t.can(p.getUUID(), perm)) return "error.no_rank_permission";
        return null;
    }

    @SuppressWarnings("resource") // the level belongs to the server
    private static boolean blockedHere(ServerPlayer p) {
        String dim = p.level().dimension().location().toString();
        for (String d : Settings.homeBlockedDims()) if (d.trim().equalsIgnoreCase(dim)) return true;
        return false;
    }

    // ---------- home ----------

    public static String setHome(ServerPlayer p) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        String err = check(p, t, TeamPerm.SET_HOME);
        if (err != null) return err;
        if (blockedHere(p)) return "home.blocked_dimension";
        t.home = Spot.of(p);
        TeamStore.markDirty();
        TeamService.tell(t, "home.set", "player", p.getName().getString(), "coords", t.home.coords());
        return null;
    }

    public static String delHome(ServerPlayer p) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        String err = check(p, t, TeamPerm.SET_HOME);
        if (err != null) return err;
        if (t.home == null) return "home.none";
        t.home = null;
        TeamStore.markDirty();
        TeamService.tell(t, "home.removed", "player", p.getName().getString());
        return null;
    }

    public static String home(ServerPlayer p) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        String err = check(p, t, TeamPerm.USE_HOME);
        if (err != null) return err;
        if (t.home == null) return "home.none";
        return start(p, t.home, Msg.raw("home.label"));
    }

    // ---------- warps ----------

    public static String checkWarpName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_]{1,16}")) return "home.warp_name";
        return null;
    }

    private static String find(Team t, String name) {
        for (String k : t.warps.keySet()) if (k.equalsIgnoreCase(name)) return k;
        return null;
    }

    public static String setWarp(ServerPlayer p, String name) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        String err = check(p, t, TeamPerm.SET_HOME);
        if (err != null) return err;
        if (!warpsOn()) return "error.feature_off";
        err = checkWarpName(name);
        if (err != null) return err;
        if (blockedHere(p)) return "home.blocked_dimension";
        String existing = find(t, name);
        if (existing == null && t.warps.size() >= maxWarps(t)) return "home.max_warps";
        if (existing != null) t.warps.remove(existing);
        Spot s = Spot.of(p);
        t.warps.put(name, s);
        TeamStore.markDirty();
        TeamService.tell(t, "home.warp_set", "warp", name, "player", p.getName().getString(), "coords", s.coords());
        return null;
    }

    public static String delWarp(ServerPlayer p, String name) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        String err = check(p, t, TeamPerm.SET_HOME);
        if (err != null) return err;
        String k = find(t, name);
        if (k == null) return "home.no_warp";
        t.warps.remove(k);
        TeamStore.markDirty();
        TeamService.tell(t, "home.warp_removed", "warp", k, "player", p.getName().getString());
        return null;
    }

    public static String warp(ServerPlayer p, String name) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        String err = check(p, t, TeamPerm.USE_HOME);
        if (err != null) return err;
        if (!warpsOn()) return "error.feature_off";
        String k = find(t, name);
        if (k == null) return "home.no_warp";
        return start(p, t.warps.get(k), k);
    }

    // ---------- teleporting ----------

    private static String start(ServerPlayer p, Spot to, String label) {
        if (to.level(Players.server(p)) == null) return "home.world_gone";
        long now = System.currentTimeMillis();
        Long until = COOLDOWN.get(p.getUUID());
        if (until != null && until > now) {
            Msg.send(p, "home.cooldown", "seconds", (until - now + 999) / 1000);
            return "";
        }
        int warmup = Settings.homeWarmup();
        if (warmup <= 0) {
            go(p, to, label);
            return null;
        }
        PENDING.put(p.getUUID(), new Pending(to, label, p.position(), now + warmup * 1000L));
        Msg.send(p, "home.warmup", "place", label, "seconds", warmup);
        return null;
    }

    private static void go(ServerPlayer p, Spot to, String label) {
        ServerLevel level = to.level(Players.server(p));
        if (level == null) {
            Msg.send(p, "home.world_gone");
            return;
        }
        p.teleportTo(level, to.x, to.y, to.z, java.util.Set.of(), to.yaw, to.pitch, true);
        int cd = Settings.homeCooldown();
        if (cd > 0) COOLDOWN.put(p.getUUID(), System.currentTimeMillis() + cd * 1000L);
        Msg.send(p, "home.arrived", "place", label);
    }

    private static void cancelHurt(UUID player) {
        if (PENDING.remove(player) == null) return;
        ServerPlayer p = TeamService.online(player);
        if (p != null) Msg.send(p, "home.hurt");
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (PENDING.isEmpty()) return;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> en = it.next();
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(en.getKey());
            Pending pd = en.getValue();
            if (p == null) {
                it.remove();
                continue;
            }
            if (p.position().distanceToSqr(pd.from()) > 0.25) {
                it.remove();
                Msg.send(p, "home.moved");
                continue;
            }
            if (now >= pd.at()) {
                it.remove();
                go(p, pd.to(), pd.label());
            }
        }
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post e) {
        if (!PENDING.isEmpty() && e.getEntity() instanceof ServerPlayer p && e.getNewDamage() > 0) cancelHurt(p.getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        PENDING.remove(e.getEntity().getUUID());
    }

    /** Warp names in the player's team (for tab completion). */
    public static java.util.List<String> warpNames(UUID player) {
        Team t = TeamStore.of(player);
        return t == null ? java.util.List.of() : new java.util.ArrayList<>(t.warps.keySet());
    }
}
