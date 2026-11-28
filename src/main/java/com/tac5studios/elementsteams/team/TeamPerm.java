package com.tac5studios.elementsteams.team;

import java.util.Locale;

/** What a team rank may do. The Leader rank can always do everything. */
public enum TeamPerm {
    INVITE("invite", "Invite", "Invite players to the team."),
    CLAIM_FOR_TEAM("claim_for_team", "Claim for Team", "Make team claims (Elements: Claims)."),
    KICK("kick", "Kick", "Kick members of a lower rank."),
    PROMOTE("promote", "Promote / Demote", "Move members of a lower rank up or down."),
    MANAGE_ALLIES("manage_allies", "Manage Allies", "Ask for, accept and end alliances."),
    SET_TAG("set_tag", "Set Tag / Color", "Change the team tag and color."),
    BANK_DEPOSIT("bank_deposit", "Use Team Bank", "Put money in the team bank."),
    BANK_WITHDRAW("bank_withdraw", "Withdraw Team Bank", "Take money out of the team bank."),
    SET_HOME("set_home", "Set Team Home", "Set the team home and add or remove team warps."),
    USE_HOME("use_home", "Use Team Home", "Teleport to the team home and team warps.");

    private final String id, label, description;

    TeamPerm(String id, String label, String description) {
        this.id = id;
        this.label = label;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    /** False for permissions of a feature that's switched off (kept out of the rank menus). */
    public boolean shown() {
        return switch (this) {
            case SET_HOME, USE_HOME -> com.tac5studios.elementsteams.config.Features.on(com.tac5studios.elementsteams.config.Features.HOME);
            case BANK_DEPOSIT, BANK_WITHDRAW -> com.tac5studios.elementsteams.config.Features.on(com.tac5studios.elementsteams.config.Features.BANK);
            default -> true;
        };
    }

    public static TeamPerm byId(String id) {
        if (id == null) return null;
        String k = id.toLowerCase(Locale.ROOT);
        for (TeamPerm p : values()) if (p.id.equals(k)) return p;
        return null;
    }
}
