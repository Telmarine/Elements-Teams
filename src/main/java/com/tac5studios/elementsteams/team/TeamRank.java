package com.tac5studios.elementsteams.team;

import java.util.LinkedHashSet;
import java.util.Set;

/** A rank inside a team. Ranks are ordered in the team's list: index 0 is the Leader rank. */
public final class TeamRank {

    public static final String LEADER = "leader";

    public String id;
    public String name;
    public Set<String> perms = new LinkedHashSet<>();

    public TeamRank() {}

    public TeamRank(String id, String name, Set<String> perms) {
        this.id = id;
        this.name = name;
        this.perms = new LinkedHashSet<>(perms);
    }

    public boolean isLeader() {
        return LEADER.equals(id);
    }

    public boolean can(TeamPerm p) {
        return isLeader() || perms.contains(p.id());
    }
}
