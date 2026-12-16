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

    public static int sameVictimMinutes() {
        return Math.max(0, FILE.num("score.same_victim_minutes", 10));
    }

    // ---------- leaderboard ----------

    public static int topPageSize() {
        return Math.max(1, FILE.num("leaderboard.page_size", FILE.num("score.top_page_size", 10)));
    }

    /** Mobs with at least this much max health count as bosses for the boss kills stat. */
    public static int bossHealth() {
        return Math.max(1, FILE.num("leaderboard.boss_health", 100));
    }

    /** Mob ids that always count as bosses. */
    public static List<String> bossMobs() {
        return FILE.strings("leaderboard.bosses");
    }

    // ---------- levels ----------

    /** The level table, level 1 first. */
    public static List<com.electronwill.nightconfig.core.Config> levels() {
        return FILE.tables("levels.levels");
    }

    // ---------- chest ----------

    public static int chestRows() {
        return Math.max(1, Math.min(6, FILE.num("chest.rows", 3)));
    }

    // ---------- glow ----------

    public static int glowRange() {
        return Math.max(8, FILE.num("glow.range", 64));
    }

    // ---------- motd / notes ----------

    public static int motdMax() {
        return Math.max(1, FILE.num("motd.max_length", 120));
    }

    public static int noteMax() {
        return Math.max(1, FILE.num("motd.note_max_length", 100));
    }

    // ---------- requests ----------

    public static int requestHours() {
        return Math.max(1, FILE.num("requests.expire_hours", 48));
    }

    public static int maxBlocked() {
        return Math.max(1, FILE.num("requests.max_blocked", 50));
    }

    // ---------- ping ----------

    public static int pingRange() {
        return Math.max(4, FILE.num("ping.range", 128));
    }

    public static int pingCooldown() {
        return Math.max(0, FILE.num("ping.cooldown_seconds", 5));
    }

    public static int pingSeconds() {
        return Math.max(1, FILE.num("ping.beam_seconds", 10));
    }

    public static String pingParticle() {
        return FILE.str("ping.particle", "minecraft:end_rod");
    }

    public static boolean pingAllies() {
        return FILE.bool("ping.allies", false);
    }

    // ---------- discord ----------

    public static String webhookId() {
        return FILE.str("discord.webhook_id", "").trim();
    }

    public static String webhookToken() {
        return FILE.str("discord.webhook_token", "").trim();
    }

    public static String webhookName() {
        return FILE.str("discord.username", "");
    }

    public static List<String> webhookEvents() {
        return FILE.strings("discord.events");
    }

    // ---------- buffs ----------

    /** The buff table: { level = n, effect = "minecraft:haste", amplifier = 0 }. */
    public static List<com.electronwill.nightconfig.core.Config> buffs() {
        return FILE.tables("buffs.buffs");
    }

    /** Teammates (besides the player) that must be within buffs.radius for buffs to apply. 0 = always. */
    public static int buffNearby() {
        return Math.max(0, FILE.num("buffs.nearby_teammates", 0));
    }

    public static int buffRadius() {
        return Math.max(1, FILE.num("buffs.radius", 32));
    }

    // ---------- auto-disband ----------

    public static int disbandDays() {
        return Math.max(1, FILE.num("auto_disband.days", 30));
    }

    public static List<String> disbandExempt() {
        return FILE.strings("auto_disband.exempt");
    }

    public static String rankName(String id, String def) {
        return FILE.str("ranks." + id + ".name", def);
    }

    /** Permissions a new team's default rank starts with. */
    public static List<String> rankPerms(String id) {
        return FILE.strings("ranks." + id + ".permissions");
    }
}
