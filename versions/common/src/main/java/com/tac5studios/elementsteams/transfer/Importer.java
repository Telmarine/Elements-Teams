package com.tac5studios.elementsteams.transfer;

import com.tac5studios.elementsteams.compat.V;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Spot;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * /teams import ftb|opac|argonauts: reads another team mod's saved files from the world folder and makes
 * Elements: Teams teams from them. The other mod doesn't have to be installed (and shouldn't be).
 * Without "confirm" it only shows what it found. Players already in a team are left where they are,
 * so running it twice doesn't make duplicates.
 */
public final class Importer {

    public static final List<String> SOURCES = List.of("ftb", "opac", "argonauts");

    /** A team as read from the other mod. */
    private static final class Found {
        String sourceId;
        String name;
        String color;
        UUID owner;
        final LinkedHashMap<UUID, String> members = new LinkedHashMap<>();
        /** Other teams (by source id) this one is allied with. */
        final Set<String> allies = new LinkedHashSet<>();
        /** Players this team counts as allies (FTB and Argonauts ally players, not teams). */
        final Set<UUID> allyPlayers = new LinkedHashSet<>();
        boolean open;
        Spot home;
    }

    private Importer() {}

    public static int run(CommandSourceStack src, String mod, boolean confirm) {
        String m = mod.toLowerCase(Locale.ROOT);
        if (!SOURCES.contains(m)) {
            Msg.fail(src, "import.unknown");
            return 0;
        }
        if (!TeamStore.loaded()) {
            Msg.fail(src, "import.not_ready");
            return 0;
        }
        MinecraftServer server = src.getServer();
        List<Found> found;
        try {
            found = switch (m) {
                case "ftb" -> ftb(server);
                case "opac" -> opac(server);
                default -> argonauts(server);
            };
        } catch (Exception e) {
            ElementsTeams.LOGGER.error("[Teams] Import from {} failed.", m, e);
            Msg.fail(src, "import.read_failed", "mod", m, "error", String.valueOf(e.getMessage()));
            return 0;
        }
        if (found == null) {
            Msg.fail(src, "import.no_data", "mod", m);
            return 0;
        }

        // Players already in a team (or in an earlier team of this import) stay where they are.
        Set<UUID> taken = new HashSet<>();
        int players = 0, skippedPlayers = 0, skippedTeams = 0;
        Map<String, LinkedHashMap<UUID, String>> keep = new LinkedHashMap<>();
        for (Found f : found) {
            LinkedHashMap<UUID, String> mem = new LinkedHashMap<>();
            for (var e : f.members.entrySet()) {
                if (TeamStore.of(e.getKey()) != null || !taken.add(e.getKey())) {
                    skippedPlayers++;
                    continue;
                }
                mem.put(e.getKey(), e.getValue());
            }
            if (mem.isEmpty()) {
                skippedTeams++;
                continue;
            }
            if (!mem.containsValue("leader")) mem.put(mem.keySet().iterator().next(), "leader");
            // leader first, so the team file reads naturally
            LinkedHashMap<UUID, String> ordered = new LinkedHashMap<>();
            mem.forEach((k, v) -> { if (v.equals("leader") && ordered.isEmpty()) ordered.put(k, v); });
            mem.forEach((k, v) -> { if (!ordered.containsKey(k)) ordered.put(k, v.equals("leader") ? "officer" : v); });
            keep.put(f.sourceId, ordered);
            players += ordered.size();
        }

        if (!confirm) {
            Msg.send(src, "import.preview", "mod", m, "teams", keep.size(), "players", players,
                    "skipped_teams", skippedTeams, "skipped_players", skippedPlayers);
            Msg.send(src, "import.confirm_hint", "mod", m);
            return 1;
        }

        Map<String, Team> made = new HashMap<>();
        Set<String> usedNames = new HashSet<>();
        for (Team t : TeamStore.all()) usedNames.add(t.name.toLowerCase(Locale.ROOT));
        for (Found f : found) {
            LinkedHashMap<UUID, String> mem = keep.get(f.sourceId);
            if (mem == null) continue;
            String name = uniqueName(cleanName(f.name), usedNames);
            usedNames.add(name.toLowerCase(Locale.ROOT));
            String tag = TeamService.tagFrom(name, null);
            Team t = TeamService.importTeam(name, tag, f.color, mem, f.open, f.home);
            made.put(f.sourceId, t);
        }
        // allies: by team id (OPAC), or by allied players' new teams (FTB, Argonauts)
        int allied = 0;
        for (Found f : found) {
            Team t = made.get(f.sourceId);
            if (t == null) continue;
            for (String a : f.allies) {
                Team o = made.get(a);
                if (o != null && TeamService.forceAlly(t, o)) allied++;
            }
            for (UUID p : f.allyPlayers) {
                Team o = TeamStore.of(p);
                if (o != null && made.containsValue(o) && TeamService.forceAlly(t, o)) allied++;
            }
        }
        TeamStore.save();
        ElementsTeams.LOGGER.info("[Teams] Imported {} teams ({} players, {} alliances) from {}.", made.size(), players, allied, m);
        Msg.sendLogged(src, "import.done", "mod", m, "teams", made.size(), "players", players, "allies", allied);
        return 1;
    }

    // ---------- FTB Teams: world/ftbteams/party/<id>.snbt ----------

    private static List<Found> ftb(MinecraftServer server) throws Exception {
        Path dir = server.getWorldPath(new LevelResource("ftbteams")).resolve("party");
        if (!Files.isDirectory(dir)) return null;
        List<Found> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path p : files.filter(x -> x.toString().endsWith(".snbt")).sorted().toList()) {
                CompoundTag t = Snbt.parse(Files.readString(p, StandardCharsets.UTF_8));
                Found f = new Found();
                f.sourceId = V.C.str(t, "id");
                f.owner = uuid(V.C.str(t, "owner"));
                CompoundTag props = V.C.compound(t, "properties");
                f.name = V.C.str(props, "ftbteams:display_name");
                f.color = color(V.C.str(props, "ftbteams:color"));
                f.open = V.C.bool(props, "ftbteams:free_to_join");
                CompoundTag ranks = V.C.compound(t, "ranks");
                for (String k : V.C.keys(ranks)) {
                    UUID id = uuid(k);
                    if (id == null) continue;
                    switch (V.C.str(ranks, k)) {
                        case "owner" -> f.members.put(id, "leader");
                        case "officer" -> f.members.put(id, "officer");
                        case "member" -> f.members.put(id, "member");
                        case "ally" -> f.allyPlayers.add(id);
                        default -> { }
                    }
                }
                if (f.owner != null && f.members.containsKey(f.owner)) f.members.put(f.owner, "leader");
                if (f.name.isBlank()) f.name = TeamService.nameOf(f.owner == null ? f.members.keySet().iterator().next() : f.owner) + "_Party";
                if (!f.members.isEmpty()) out.add(f);
            }
        }
        return out;
    }

    // ---------- Open Parties and Claims: world/data/openpartiesandclaims/parties/<id>.nbt ----------

    private static List<Found> opac(MinecraftServer server) throws Exception {
        Path base = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("openpartiesandclaims");
        Path dir = base.resolve("parties");
        if (!Files.isDirectory(dir)) return null;
        List<Found> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path p : files.filter(x -> x.toString().endsWith(".nbt")).sorted().toList()) {
                CompoundTag t = NbtIo.read(p);
                if (t == null) continue;
                Found f = new Found();
                String file = p.getFileName().toString();
                f.sourceId = file.substring(0, file.length() - 4);
                CompoundTag owner = V.C.compound(t, "owner");
                if (V.C.uuid(owner, "uuid") == null) continue;
                f.owner = V.C.uuid(owner, "uuid");
                f.members.put(f.owner, "leader");
                for (Tag e : V.C.list(t, "members")) {
                    CompoundTag mt = (CompoundTag) e;
                    if (V.C.uuid(mt, "uuid") == null) continue;
                    String rank = V.C.str(mt, "rank");
                    f.members.put(V.C.uuid(mt, "uuid"), rank.equals("ADMIN") || rank.equals("MODERATOR") ? "officer" : "member");
                }
                for (Tag e : V.C.list(t, "allies")) {
                    UUID ally = V.C.uuid(e);
                    if (ally != null) f.allies.add(ally.toString());
                }
                f.name = opacName(base, f.owner);
                if (f.name.isBlank()) f.name = V.C.str(owner, "username") + "_Party";
                out.add(f);
            }
        }
        return out;
    }

    /** The party name a player set in OPAC (playerConfig.parties.name in their player config). */
    private static String opacName(Path base, UUID owner) {
        Path cfg = base.resolve("player-configs").resolve(owner + ".toml");
        if (!Files.exists(cfg)) return "";
        try (CommentedFileConfig c = CommentedFileConfig.builder(cfg).build()) {
            c.load();
            Object v = c.get("playerConfig.parties.name");
            return v instanceof String s ? s : "";
        } catch (Exception e) {
            return "";
        }
    }

    // ---------- Argonauts guilds: world/data/argonauts_guilds.dat ----------

    private static List<Found> argonauts(MinecraftServer server) throws Exception {
        Path file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("argonauts_guilds.dat");
        if (!Files.exists(file)) return null;
        CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        CompoundTag data = V.C.hasCompound(root, "data") ? V.C.compound(root, "data") : root;
        CompoundTag guilds = V.C.compound(data, "guilds");
        List<Found> out = new ArrayList<>();
        for (String id : V.C.keys(guilds)) {
            CompoundTag g = V.C.compound(guilds, id);
            Found f = new Found();
            f.sourceId = id;
            CompoundTag members = V.C.compound(g, "members");
            for (String k : V.C.keys(members)) {
                UUID p = uuid(k);
                if (p == null) continue;
                CompoundTag mt = V.C.compound(members, k);
                switch (V.C.str(mt, "status").toLowerCase(Locale.ROOT)) {
                    case "owner" -> {
                        f.owner = p;
                        f.members.put(p, "leader");
                    }
                    case "member" -> f.members.put(p, managesGuild(V.C.compound(mt, "permissions")) ? "officer" : "member");
                    case "allied" -> f.allyPlayers.add(p);
                    default -> { }
                }
            }
            CompoundTag set = V.C.compound(g, "settings");
            f.name = V.C.str(set, "displayName");
            f.color = color(V.C.str(set, "color"));
            f.open = V.C.bool(set, "public");
            if (V.C.hasCompound(set, "headquarters")) {
                CompoundTag hq = V.C.compound(set, "headquarters");
                BlockPos pos = BlockPos.of(V.C.lng(hq, "pos"));
                f.home = new Spot(V.C.str(hq, "dimension"), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            }
            if (f.name.isBlank() && !f.members.isEmpty()) f.name = TeamService.nameOf(f.owner != null ? f.owner : f.members.keySet().iterator().next()) + "_Guild";
            if (!f.members.isEmpty()) out.add(f);
        }
        return out;
    }

    /** A guild member who can manage other members counts as an Officer. */
    private static boolean managesGuild(CompoundTag perms) {
        for (String k : V.C.keys(perms)) {
            if (V.C.bool(perms, k) && (k.contains("manage") || k.contains("kick") || k.contains("invite") || k.contains("settings"))) return true;
        }
        return false;
    }

    // ---------- helpers ----------

    private static UUID uuid(String s) {
        try {
            return s == null || s.isBlank() ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** "#RRGGBB", "#AARRGGBB" or a color name, as a Teams color code; null = the default color. */
    static String color(String c) {
        if (c == null || c.isBlank()) return null;
        String v = c.trim();
        if (v.startsWith("#")) {
            String hex = v.substring(1);
            if (hex.matches("[0-9a-fA-F]{6,8}")) return "&#" + hex.substring(hex.length() - 6).toUpperCase(Locale.ROOT);
            return null;
        }
        // The 16 colors are the first ChatFormatting values, in code order 0-9, a-f.
        for (ChatFormatting f : ChatFormatting.values()) {
            if (f.ordinal() < 16 && f.name().equalsIgnoreCase(v)) return "&" + "0123456789abcdef".charAt(f.ordinal());
        }
        return null;
    }

    /** Strips color codes and anything a team name can't have, and keeps it within the length limits. */
    static String cleanName(String raw) {
        String s = raw == null ? "" : raw.replaceAll("[§&][0-9a-fk-orA-FK-OR]", "").replaceAll("&#[0-9a-fA-F]{6}", "");
        s = s.trim().replaceAll("\\s+", "_").replaceAll("[^A-Za-z0-9_]", "");
        if (s.length() > Settings.nameMax()) s = s.substring(0, Settings.nameMax());
        if (s.length() < Settings.nameMin()) s = s.isEmpty() ? "Team" : s + "_Team";
        if (s.length() < Settings.nameMin()) s = s + "_".repeat(Settings.nameMin() - s.length());
        return s.length() > Settings.nameMax() ? s.substring(0, Settings.nameMax()) : s;
    }

    private static String uniqueName(String name, Set<String> used) {
        if (!used.contains(name.toLowerCase(Locale.ROOT)) && TeamService.checkName(name, null) == null) return name;
        for (int i = 2; i < 1000; i++) {
            String n = String.valueOf(i);
            String base = name.length() + n.length() > Settings.nameMax() ? name.substring(0, Settings.nameMax() - n.length()) : name;
            String c = base + n;
            if (!used.contains(c.toLowerCase(Locale.ROOT)) && TeamService.checkName(c, null) == null) return c;
        }
        return name;
    }
}
