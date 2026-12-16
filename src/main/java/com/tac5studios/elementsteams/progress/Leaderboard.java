package com.tac5studios.elementsteams.progress;

import com.tac5studios.elementsteams.bank.Bank;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamStore;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** /team top: teams ranked by one stat. */
public final class Leaderboard {

    /** The stats teams can be ranked by. */
    public enum Stat {
        SCORE("score"), KILLS("kills"), DEATHS("deaths"), KD("kd"), MOB_KILLS("mob_kills"), BOSS_KILLS("boss_kills"),
        MEMBERS("members"), LEVEL("level"), BANK("bank");

        public final String id;

        Stat(String id) {
            this.id = id;
        }

        /** False when the feature behind this stat is switched off. */
        public boolean shown() {
            return switch (this) {
                case SCORE -> Score.on();
                case LEVEL -> Levels.on();
                case BANK -> Bank.available();
                default -> true;
            };
        }

        public static Stat byId(String id) {
            if (id == null) return null;
            String k = id.toLowerCase(Locale.ROOT);
            for (Stat s : values()) if (s.id.equals(k)) return s;
            return null;
        }
    }

    private Leaderboard() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.LEADERBOARD);
    }

    /** The stat /team top uses with no stat given: score when it's on, kills otherwise. */
    public static Stat defaultStat() {
        return Score.on() ? Stat.SCORE : Stat.KILLS;
    }

    public static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (Stat s : Stat.values()) if (s.shown()) out.add(s.id);
        return out;
    }

    /** Sort value; K/D is kills per death x 100 so it sorts as a whole number. */
    private static long value(Team t, Stat s) {
        return switch (s) {
            case SCORE -> t.score;
            case KILLS -> t.kills;
            case DEATHS -> t.deaths;
            case KD -> t.deaths == 0 ? t.kills * 100 : t.kills * 100 / t.deaths;
            case MOB_KILLS -> t.mobKills;
            case BOSS_KILLS -> t.bossKills;
            case MEMBERS -> t.members.size();
            case LEVEL -> Levels.of(t);
            case BANK -> {
                BigInteger b = Bank.balance(t);
                yield b.bitLength() > 62 ? Long.MAX_VALUE : b.longValue();
            }
        };
    }

    /** The stat as players see it. */
    public static String shown(Team t, Stat s) {
        return switch (s) {
            case KD -> String.format(Locale.ROOT, "%.2f", t.deaths == 0 ? (double) t.kills : (double) t.kills / t.deaths);
            case BANK -> Bank.format(Bank.balance(t));
            default -> String.valueOf(value(t, s));
        };
    }

    /** Teams from highest to lowest in this stat (team name breaks ties). */
    public static List<Team> top(Stat s) {
        List<Team> out = new ArrayList<>(TeamStore.all());
        out.sort(Comparator.<Team>comparingLong(t -> value(t, s)).reversed().thenComparing(t -> t.name.toLowerCase(Locale.ROOT)));
        return out;
    }
}
