package com.tac5studios.elementsteams.api;

import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.chat.TeamChat;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamStore;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Public API. Static methods with plain Java types only, so other mods can call it by reflection
 * without compiling against Teams. Every method is safe to call when Teams is inactive (it then reports no teams).
 * <p>
 * Used by Elements: Claims (team claims), Elements: Nexus ({team}, team and ally chat) and Codex: Cartography.
 */
@SuppressWarnings("unused") // public API: called by other mods
public final class TeamsAPI {

    private static final List<Consumer<UUID>> DISBAND = new CopyOnWriteArrayList<>();

    private TeamsAPI() {}

    /** True when teams are running and other mods may use them. */
    public static boolean active() {
        return Features.on(Features.TEAMS, Features.API) && TeamStore.loaded();
    }

    private static Team team(UUID id) {
        return active() ? TeamStore.get(id) : null;
    }

    /** The player's team id, or null. */
    public static UUID teamOf(UUID player) {
        if (!active() || player == null) return null;
        Team t = TeamStore.of(player);
        return t == null ? null : t.id;
    }

    public static String name(UUID team) {
        Team t = team(team);
        return t == null ? null : t.name;
    }

    /** The leader, or null when the team is gone. */
    public static UUID leader(UUID team) {
        Team t = team(team);
        return t == null ? null : t.leader();
    }

    public static int size(UUID team) {
        Team t = team(team);
        return t == null ? 0 : t.members.size();
    }

    public static boolean isMember(UUID team, UUID player) {
        Team t = team(team);
        return t != null && t.members.containsKey(player);
    }

    public static List<UUID> members(UUID team) {
        Team t = team(team);
        return t == null ? List.of() : new ArrayList<>(t.members.keySet());
    }

    public static List<UUID> allies(UUID team) {
        Team t = team(team);
        return t == null ? List.of() : new ArrayList<>(t.allies);
    }

    public static boolean isTeammate(UUID a, UUID b) {
        UUID ta = teamOf(a);
        return ta != null && ta.equals(teamOf(b));
    }

    public static boolean isAlly(UUID a, UUID b) {
        Team ta = active() ? TeamStore.of(a) : null, tb = active() ? TeamStore.of(b) : null;
        return ta != null && tb != null && ta.allies.contains(tb.id);
    }

    /** True when the player's team rank has this permission (ids like "claim_for_team", "invite"). */
    public static boolean can(UUID player, String permission) {
        if (!active()) return false;
        Team t = TeamStore.of(player);
        TeamPerm p = TeamPerm.byId(permission);
        return t != null && p != null && t.can(player, p);
    }

    /** Chunks the team may claim: chunks_per_member × members, capped by max_team_chunks (0 = no cap). */
    public static int claimAllowance(UUID team) {
        Team t = team(team);
        if (t == null) return 0;
        long v = (long) Settings.chunksPerMember() * t.members.size();
        int cap = Settings.maxTeamChunks();
        if (cap > 0) v = Math.min(v, cap);
        return (int) Math.min(Integer.MAX_VALUE, v);
    }

    public static UUID teamByName(String name) {
        if (!active()) return null;
        Team t = TeamStore.byName(name);
        return t == null ? null : t.id;
    }

    public static List<String> teamNames() {
        if (!active()) return List.of();
        List<String> out = new ArrayList<>();
        for (Team t : TeamStore.all()) out.add(t.name);
        return out;
    }

    /** Called with the team id after a team disbands. */
    public static void onDisband(Consumer<UUID> listener) {
        if (listener != null) DISBAND.add(listener);
    }

    public static void fireDisband(UUID team) {
        for (Consumer<UUID> l : DISBAND) {
            try {
                l.accept(team);
            } catch (RuntimeException ex) {
                ElementsTeams.LOGGER.warn("[Teams] A disband listener failed: {}", ex.toString());
            }
        }
    }

    // ---------- Elements: Nexus ----------

    /** The player's colored team tag with & codes (e.g. "&bFOX"), "" when they have no team. */
    public static String tag(UUID player) {
        if (!active()) return "";
        Team t = TeamStore.of(player);
        return t == null ? "" : t.coloredTag();
    }

    /** The team color code (e.g. "&b"), "" when none. */
    public static String color(UUID team) {
        Team t = team(team);
        return t == null || t.color == null ? "" : t.color;
    }

    /** The team's score (0 when score is off or the team is gone). */
    public static long score(UUID team) {
        Team t = team(team);
        return t == null ? 0 : t.score;
    }

    /** Adds score to a team (negative takes it away). For other mods and datapack bridges. */
    public static void addScore(UUID team, long amount) {
        Team t = team(team);
        if (t != null && com.tac5studios.elementsteams.progress.Score.on()) com.tac5studios.elementsteams.progress.Score.add(t, amount);
    }

    /** The team's level (1 when levels are off). */
    public static int level(UUID team) {
        Team t = team(team);
        return t == null ? 0 : com.tac5studios.elementsteams.progress.Levels.of(t);
    }

    /** The chat channel the player switched to: "team", "ally" or "". */
    public static String chatChannel(UUID player) {
        return active() ? TeamChat.channel(player) : "";
    }

    /** Online players who get a message in this channel. */
    public static List<UUID> recipients(UUID player, String channel) {
        return active() ? TeamChat.recipients(player, channel) : List.of();
    }
}
