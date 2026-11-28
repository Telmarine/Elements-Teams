package com.tac5studios.elementsteams.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;

import java.util.List;

/**
 * Master Control File: config/elements_teams/features.toml
 * Feature off = everything under it off. Feature on = each child switch decides.
 * Switches marked (restart) need a server restart; everything else in settings.toml and messages.toml
 * reloads with /teams reload.
 */
public final class Features {

    public static ModConfigSpec SPEC;

    public static BooleanValue TEAMS, CREATE, OPEN_JOIN, TRANSFER;
    public static BooleanValue CHAT, TEAM_CHAT, ALLY_CHAT, CHAT_TOGGLE;
    public static BooleanValue ALLIES;
    public static BooleanValue FRIENDLY_FIRE, FF_ALLIES, FF_PETS;
    public static BooleanValue DISPLAY_CHAT_TAG;
    public static BooleanValue MENU, MENU_SOUNDS;
    public static BooleanValue BANK, BANK_REFUND;
    public static BooleanValue HOME, WARPS;
    public static BooleanValue SCORE, SCORE_TOP;
    public static BooleanValue LEVELS;
    public static BooleanValue IMPORT;
    public static BooleanValue API;
    public static BooleanValue ADMIN, ADMIN_RELOAD;
    public static BooleanValue OVERLAP_FORCE;
    public static ModConfigSpec.ConfigValue<List<? extends String>> OVERLAP_MODS;

    private static void build() {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment(
                "Elements: Teams master switches (Master Control File).",
                "Feature off turns off everything under it.",
                "Feature on lets each switch under it decide.",
                "Switches marked (restart) need a server restart.",
                "Numbers and names live in settings.toml and messages.toml (/teams reload)."
        );

        b.comment("Teams: create, invite, join, leave, kick, ranks.").push("teams");
        TEAMS = sw(b, "enabled", true, "Turn teams on or off. Off = no team commands; saved teams are kept. (restart)");
        CREATE = sw(b, "create", true, "Players can create teams with /team create.");
        OPEN_JOIN = sw(b, "open_join", true, "Leaders can make their team open, so anyone can /team join it without an invite.");
        TRANSFER = sw(b, "transfer", true, "Leaders can hand the team to another member with /team transfer.");
        b.pop();

        b.comment("Team chat (/tc) and ally chat (/ac).").push("chat");
        CHAT = sw(b, "enabled", true, "Turn team and ally chat on or off. (restart)");
        TEAM_CHAT = sw(b, "team_chat", true, "/tc <message> sends to your team.");
        ALLY_CHAT = sw(b, "ally_chat", true, "/ac <message> sends to your team and your allies.");
        CHAT_TOGGLE = sw(b, "toggle", true, "/tc or /ac on its own switches all your chat to that channel (again to switch back).");
        b.pop();

        b.comment("Allies: two teams that agree to ally. How many: max_allies in settings.toml.").push("allies");
        ALLIES = sw(b, "enabled", true, "Turn allies on or off.");
        b.pop();

        b.comment("No damage between team members.").push("friendly_fire");
        FRIENDLY_FIRE = sw(b, "enabled", true, "Block damage between members of the same team (each team can turn it back on in its settings).");
        FF_ALLIES = sw(b, "allies", true, "Also block damage between allied teams.");
        FF_PETS = sw(b, "pets", true, "Also protect teammates' tamed animals.");
        b.pop();

        b.comment("Showing the team tag.").push("display");
        DISPLAY_CHAT_TAG = sw(b, "chat_tag", true, "Put the team tag in front of player names in chat. Skipped when Elements: Nexus is installed (Nexus shows {team} itself).");
        b.pop();

        b.comment("The /team menu.").push("menu");
        MENU = sw(b, "enabled", true, "/team opens the team menu.");
        MENU_SOUNDS = sw(b, "sounds", true, "Click sounds in the menu.");
        b.pop();

        b.comment("Team bank. Needs Elements: Vault and an economy mod that supports named accounts.").push("bank");
        BANK = sw(b, "enabled", true, "Turn the team bank on or off.");
        BANK_REFUND = sw(b, "refund_on_disband", true, "When a team disbands, pay back each player's deposits, then split what's left between the members.");
        b.pop();

        b.comment("Team home and warps: /team home, /team sethome, /team warp. Off by default (servers that limit travel leave it off).").push("home");
        HOME = sw(b, "enabled", false, "Turn the team home on or off. (restart)");
        WARPS = sw(b, "warps", true, "Team warps as well as the home. How many: [home] warps in settings.toml, plus levels.");
        b.pop();

        b.comment("Team score: points for kills, lost on death. Numbers in settings.toml [score].").push("score");
        SCORE = sw(b, "enabled", false, "Turn team score on or off. (restart)");
        SCORE_TOP = sw(b, "top", true, "/team top leaderboard.");
        b.pop();

        b.comment("Team levels: a higher level gives more member slots and warps. Levels go by score or bank balance (settings.toml [levels]).").push("levels");
        LEVELS = sw(b, "enabled", false, "Turn team levels on or off.");
        b.pop();

        b.comment("Other mods (Elements: Claims, Elements: Nexus, Codex: Cartography) read teams through TeamsAPI.").push("api");
        API = sw(b, "enabled", true, "Let other mods see teams.");
        b.pop();

        b.comment("Staff commands.").push("admin");
        ADMIN = sw(b, "enabled", true, "/teams admin commands. (restart)");
        ADMIN_RELOAD = sw(b, "reload", true, "/teams reload reloads settings.toml and messages.toml. (restart)");
        IMPORT = sw(b, "import", true, "/teams import ftb|opac|argonauts brings teams over from another team mod. (restart)");
        b.pop();

        b.comment("Overlap guard: when another team mod is installed, Teams stays inactive so the two never fight.",
                "To move over: remove the other mod, restart, then run /teams import.").push("overlap_guard");
        OVERLAP_FORCE = sw(b, "force_on", false, "Run Teams even with another team mod installed. Not recommended.");
        OVERLAP_MODS = b.comment("Extra mod ids that count as another team mod (FTB Teams, Open Parties and Claims and Argonauts are always checked).")
                .defineListAllowEmpty("mods", List.of(), () -> "", o -> o instanceof String);
        b.pop();

        SPEC = b.build();
    }

    private Features() {}

    private static BooleanValue sw(ModConfigSpec.Builder b, String key, boolean def, String comment) {
        return b.comment(comment).define(key, def);
    }

    public static void register(ModContainer container) {
        build();
        container.registerConfig(ModConfig.Type.COMMON, SPEC, "elements_teams/features.toml");
    }

    /** True when the switch is on and Teams is running (not held back by the overlap guard). */
    public static boolean on(BooleanValue feature) {
        if (feature == null) return false;
        if (feature != OVERLAP_FORCE && feature != ADMIN && feature != ADMIN_RELOAD && OverlapGuard.active()) return false;
        try {
            return feature.getAsBoolean();
        } catch (IllegalStateException notLoaded) {
            return feature.getDefault();
        }
    }

    public static boolean on(BooleanValue feature, BooleanValue child) {
        return on(feature) && on(child);
    }

    public static List<? extends String> overlapMods() {
        try {
            return OVERLAP_MODS.get();
        } catch (IllegalStateException notLoaded) {
            return List.of();
        }
    }
}
