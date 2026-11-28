package com.tac5studios.elementsteams.config;

import com.tac5studios.elementsteams.ElementsTeams;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

import java.util.List;
import java.util.Locale;

/** config/elements_teams/settings.toml. Reloads with /teams reload. */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class Settings {

    public static final TomlFile FILE = new TomlFile("settings.toml");

    private Settings() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAboutToStart(ServerAboutToStartEvent e) {
        load();
    }

    public static void load() {
        FILE.load();
    }

    public static int maxMembers() {
        return Math.max(1, FILE.num("teams.max_members", 10));
    }

    public static int maxAllies() {
        return Math.max(0, FILE.num("teams.max_allies", 3));
    }

    public static int inviteSeconds() {
        return Math.max(10, FILE.num("invites.expire_seconds", 120));
    }

    public static int nameMin() {
        return Math.max(1, FILE.num("names.min_length", 3));
    }

    public static int nameMax() {
        return Math.max(nameMin(), FILE.num("names.max_length", 16));
    }

    public static int tagMax() {
        return Math.max(1, FILE.num("tag.max_length", 4));
    }

    public static String defaultColor() {
        return FILE.str("tag.default_color", "&b");
    }

    public static List<String> colors() {
        List<String> c = FILE.strings("tag.colors");
        return c.isEmpty() ? List.of("&b") : c;
    }

    /** True when a name or tag contains a blocked word (letters only, any case). */
    public static boolean blocked(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        for (String w : FILE.strings("names.blocked_words")) {
            if (!w.isBlank() && t.contains(w.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    public static String chatTag() {
        return FILE.str("chat.tag", "&8[{tag}&8] ");
    }

    public static String teamFormat() {
        return FILE.str("chat.team_format", "&a[Team] &f{player}&7: &f{message}");
    }

    public static String allyFormat() {
        return FILE.str("chat.ally_format", "&d[Ally] {team} &f{player}&7: &f{message}");
    }

    public static int chunksPerMember() {
        return Math.max(0, FILE.num("claims.chunks_per_member", 100));
    }

    public static int maxTeamChunks() {
        return Math.max(0, FILE.num("claims.max_team_chunks", 0));
    }

    public static String bankCurrency() {
        return FILE.str("bank.currency", "");
    }

    public static int saveSeconds() {
        return Math.max(10, FILE.num("storage.save_seconds", 60));
    }

    public static int backupsKept() {
        return Math.max(0, FILE.num("storage.backups", 10));
    }

    // ---------- home ----------

    public static int homeWarmup() {
        return Math.max(0, FILE.num("home.warmup_seconds", 3));
    }

    public static int homeCooldown() {
        return Math.max(0, FILE.num("home.cooldown_seconds", 60));
    }

    public static int baseWarps() {
        return Math.max(0, FILE.num("home.warps", 1));
    }

    public static List<String> homeBlockedDims() {
        return FILE.strings("home.blocked_dimensions");
    }

    // ---------- score ----------

    public static int playerKillPoints() {
        return Math.max(0, FILE.num("score.player_kill", 10));
    }

    public static int deathPoints() {
        return Math.max(0, FILE.num("score.death", 5));
    }

    public static boolean deathByPlayerOnly() {
        return FILE.bool("score.death_by_player_only", true);
    }

    public static int hostileKillPoints() {
        return Math.max(0, FILE.num("score.hostile_kill", 0));
    }

    public static int sameVictimMinutes() {
        return Math.max(0, FILE.num("score.same_victim_minutes", 10));
    }

    public static int topPageSize() {
        return Math.max(1, FILE.num("score.top_page_size", 10));
    }

    // ---------- levels ----------

    /** "score" or "bank". */
    public static String levelsBy() {
        return FILE.str("levels.by", "score").toLowerCase(Locale.ROOT);
    }

    /** The level table, level 1 first. */
    public static List<com.electronwill.nightconfig.core.Config> levels() {
        return FILE.tables("levels.levels");
    }

    public static String rankName(String id, String def) {
        return FILE.str("ranks." + id + ".name", def);
    }

    /** Permissions a new team's default rank starts with. */
    public static List<String> rankPerms(String id) {
        return FILE.strings("ranks." + id + ".permissions");
    }
}
