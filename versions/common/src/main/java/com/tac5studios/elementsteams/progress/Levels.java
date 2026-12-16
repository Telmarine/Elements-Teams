package com.tac5studios.elementsteams.progress;

import com.electronwill.nightconfig.core.Config;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;

import java.util.List;

/**
 * Team levels from settings.toml [levels]: each level needs a score and gives extra member slots and warps.
 * Level 1 is the first entry.
 */
public final class Levels {

    /** One row of the level table. */
    public record Level(int number, long need, int members, int warps) {}

    private Levels() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.LEVELS);
    }

    public static Level row(int number) {
        List<Config> table = Settings.levels();
        if (table.isEmpty()) return new Level(1, 0, 0, 0);
        Config c = table.get(Math.max(0, Math.min(number, table.size()) - 1));
        return new Level(Math.max(1, Math.min(number, table.size())), num(c, "need"), (int) num(c, "members"), (int) num(c, "warps"));
    }

    public static int max() {
        return Math.max(1, Settings.levels().size());
    }

    private static long num(Config c, String key) {
        Object v = c.get(key);
        return v instanceof Number n ? Math.max(0, n.longValue()) : 0;
    }

    /** The level the team is at now. */
    public static int of(Team t) {
        if (!on()) return 1;
        int level = 1;
        List<Config> table = Settings.levels();
        for (int i = 0; i < table.size(); i++) if (t.score >= num(table.get(i), "need")) level = i + 1;
        return level;
    }

    public static int extraMembers(Team t) {
        return on() ? row(of(t)).members() : 0;
    }

    public static int extraWarps(Team t) {
        return on() ? row(of(t)).warps() : 0;
    }

    /** Next level's need, or -1 at the top. */
    public static long nextNeed(Team t) {
        int l = of(t);
        return l >= max() ? -1 : row(l + 1).need();
    }

    /** Re-works out the level and tells the team when it went up. */
    public static void check(Team t) {
        if (t == null || !on()) return;
        int now = of(t);
        if (now != t.teamLevel) {
            boolean up = now > t.teamLevel;
            t.teamLevel = now;
            TeamStore.markDirty();
            if (up) {
                TeamService.tell(t, "level.up", "level", now, "members", TeamService.maxMembers(t), "warps", com.tac5studios.elementsteams.home.TeamHomes.maxWarps(t));
                com.tac5studios.elementsteams.discord.Webhook.post("level_up", "team", t.name, "level", now);
            }
        }
    }
}
