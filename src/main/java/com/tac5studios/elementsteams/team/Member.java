package com.tac5studios.elementsteams.team;

/** One player in a team: their rank and when they joined (oldest member wins ties for leadership). */
public final class Member {

    public String rank;
    public long joined;

    public Member() {}

    public Member(String rank, long joined) {
        this.rank = rank;
        this.joined = joined;
    }
}
