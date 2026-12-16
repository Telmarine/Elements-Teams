package com.tac5studios.elementsteams.team;

/** One player in a team: their rank and when they joined (oldest member wins ties for leadership). */
public final class Member {

    public String rank;
    public long joined;
    /** Last time the player was online (ms); 0 = not seen since this was added. */
    public long lastSeen;
    /** Note about this member, kept by ranks with the member_notes permission ("" = none). */
    public String note = "";

    public Member() {}

    public Member(String rank, long joined) {
        this.rank = rank;
        this.joined = joined;
    }
}
