package com.tac5studios.elementsteams.team;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A team as saved in teams.json. */
public final class Team {

    public UUID id;
    public String name;
    public String tag;
    public String color;
    /** Ranks from highest to lowest. ranks[0] is always the Leader rank. */
    public List<TeamRank> ranks = new ArrayList<>();
    public Map<UUID, Member> members = new LinkedHashMap<>();
    public Set<UUID> allies = new LinkedHashSet<>();
    /** Teams that asked us to ally (we can accept). */
    public Set<UUID> allyRequests = new LinkedHashSet<>();
    /** Open = anyone can /team join. */
    public boolean open;
    /** True = members can hurt each other. */
    public boolean friendlyFire;
    public long created;
    /** Team home (null = none). */
    public Spot home;
    /** Team warps by name. */
    public Map<String, Spot> warps = new LinkedHashMap<>();
    /** Team score (PvP kills, deaths, staff changes). */
    public long score;
    /** The level the team last reached (used to tell the team when it goes up). */
    public int teamLevel = 1;
    /** Message of the day shown to members when they join ("" = none). */
    public String motd = "";
    /** Players who asked to join -> when they asked (ms). */
    public Map<UUID, Long> requests = new LinkedHashMap<>();
    /** Players who can't ask to join, join or be invited. */
    public Set<UUID> blocked = new LinkedHashSet<>();
    /** Leaderboard stats. */
    public long kills, deaths, mobKills, bossKills;
    /** Data version: 2 = rank permissions added in the gap update have been handed out. */
    public int dataVersion;

    public UUID leader() {
        for (Map.Entry<UUID, Member> e : members.entrySet()) if (TeamRank.LEADER.equals(e.getValue().rank)) return e.getKey();
        return null;
    }

    public TeamRank rank(String id) {
        for (TeamRank r : ranks) if (r.id.equals(id)) return r;
        return null;
    }

    public TeamRank rankOf(UUID player) {
        Member m = members.get(player);
        if (m == null) return null;
        TeamRank r = rank(m.rank);
        return r != null ? r : lowest();
    }

    public TeamRank lowest() {
        return ranks.getLast();
    }

    /** The player's rank name, "-" when they aren't in the team. */
    public String rankName(UUID player) {
        TeamRank r = rankOf(player);
        return r == null ? "-" : r.name;
    }

    /** Position in the rank list: 0 = Leader, higher = lower rank. Not in the team = MAX. */
    public int level(UUID player) {
        TeamRank r = rankOf(player);
        return r == null ? Integer.MAX_VALUE : ranks.indexOf(r);
    }

    public boolean can(UUID player, TeamPerm p) {
        TeamRank r = rankOf(player);
        return r != null && r.can(p);
    }

    /** Members from highest rank to lowest, oldest first within a rank. */
    public List<UUID> sortedMembers() {
        List<UUID> out = new ArrayList<>(members.keySet());
        out.sort(Comparator.comparingInt(this::level).thenComparingLong(u -> members.get(u).joined));
        return out;
    }

    /** "&b" + tag, the way chat and the tab list show it. */
    public String coloredTag() {
        return (color == null ? "" : color) + (tag == null ? "" : tag);
    }
}
