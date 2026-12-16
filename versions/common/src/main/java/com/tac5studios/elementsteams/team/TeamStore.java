package com.tac5studios.elementsteams.team;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Settings;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * All teams, saved in world/elements_teams/teams.json.
 * Saved on a timer when something changed, and when the server stops. A copy goes to backups/ at every start.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class TeamStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static final Map<UUID, Team> TEAMS = new LinkedHashMap<>();
    private static final Map<UUID, UUID> BY_PLAYER = new HashMap<>();
    private static Path folder;
    private static boolean dirty, loaded;
    private static int timer;
    private static MinecraftServer server;

    private TeamStore() {}

    public static MinecraftServer server() {
        return server;
    }

    public static Path folder() {
        return folder;
    }

    public static boolean loaded() {
        return loaded;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onStarting(ServerStartingEvent e) {
        server = e.getServer();
        folder = server.getWorldPath(LevelResource.ROOT).resolve("elements_teams");
        load();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (!dirty || ++timer < Settings.saveSeconds() * 20) return;
        timer = 0;
        save();
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        save();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        TEAMS.clear();
        BY_PLAYER.clear();
        loaded = false;
        server = null;
    }

    private static Path file() {
        return folder.resolve("teams.json");
    }

    private static void load() {
        TEAMS.clear();
        BY_PLAYER.clear();
        Path f = file();
        try {
            Files.createDirectories(folder);
            if (Files.exists(f)) {
                backup(f);
                try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                    List<Team> list = GSON.fromJson(r, new TypeToken<List<Team>>() {}.getType());
                    if (list != null) for (Team t : list) {
                        if (t == null || t.id == null || t.members.isEmpty() || t.ranks.isEmpty()) continue;
                        if (t.warps == null) t.warps = new java.util.LinkedHashMap<>();
                        if (t.allies == null) t.allies = new java.util.LinkedHashSet<>();
                        if (t.allyRequests == null) t.allyRequests = new java.util.LinkedHashSet<>();
                        if (t.teamLevel < 1) t.teamLevel = 1;
                        if (t.motd == null) t.motd = "";
                        if (t.requests == null) t.requests = new java.util.LinkedHashMap<>();
                        if (t.blocked == null) t.blocked = new java.util.LinkedHashSet<>();
                        for (Member m : t.members.values()) if (m.note == null) m.note = "";
                        upgrade(t);
                        TEAMS.put(t.id, t);
                    }
                }
            }
            loaded = true;
        } catch (Exception ex) {
            // Never start on an empty store over a file we couldn't read: teams would be lost on the next save.
            loaded = false;
            ElementsTeams.LOGGER.error("[Teams] Could not read {}. Teams are off until it's fixed (restore a copy from backups/).", f, ex);
            return;
        }
        reindex();
        ElementsTeams.LOGGER.info("[Teams] Loaded {} teams.", TEAMS.size());
    }

    /** Teams saved before the gap update: give their default ranks the new permissions from settings.toml. */
    private static void upgrade(Team t) {
        if (t.dataVersion >= 2) return;
        for (TeamRank r : t.ranks) {
            if (r.isLeader()) continue;
            if (!"officer".equals(r.id) && !"member".equals(r.id)) continue;
            for (String p : Settings.rankPerms(r.id)) {
                TeamPerm perm = TeamPerm.byId(p);
                if (perm == TeamPerm.USE_CHEST || perm == TeamPerm.SET_MOTD || perm == TeamPerm.MEMBER_NOTES || perm == TeamPerm.BLOCKLIST) r.perms.add(perm.id());
            }
        }
        t.dataVersion = 2;
        dirty = true;
    }

    private static void backup(Path f) {
        int keep = Settings.backupsKept();
        if (keep <= 0) return;
        try {
            Path dir = folder.resolve("backups");
            Files.createDirectories(dir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            Files.copy(f, dir.resolve("teams-" + stamp + ".json"), StandardCopyOption.REPLACE_EXISTING);
            try (Stream<Path> s = Files.list(dir)) {
                List<Path> old = new ArrayList<>(s.filter(p -> p.getFileName().toString().startsWith("teams-")).sorted(Comparator.reverseOrder()).toList());
                for (int i = keep; i < old.size(); i++) Files.deleteIfExists(old.get(i));
            }
        } catch (IOException ex) {
            ElementsTeams.LOGGER.warn("[Teams] Backup failed: {}", ex.toString());
        }
    }

    public static synchronized void save() {
        if (!loaded || folder == null) return;
        dirty = false;
        Path f = file();
        Path tmp = folder.resolve("teams.json.tmp");
        try {
            Files.createDirectories(folder);
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(new ArrayList<>(TEAMS.values()), w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            dirty = true;
            ElementsTeams.LOGGER.error("[Teams] Could not save {}.", f, ex);
        }
    }

    public static void markDirty() {
        dirty = true;
    }

    private static void reindex() {
        BY_PLAYER.clear();
        for (Team t : TEAMS.values()) for (UUID m : t.members.keySet()) BY_PLAYER.put(m, t.id);
    }

    // ---------- reading ----------

    public static Collection<Team> all() {
        return TEAMS.values();
    }

    public static Team get(UUID id) {
        return id == null ? null : TEAMS.get(id);
    }

    public static Team of(UUID player) {
        UUID id = BY_PLAYER.get(player);
        return id == null ? null : TEAMS.get(id);
    }

    public static Team byName(String name) {
        if (name == null) return null;
        for (Team t : TEAMS.values()) if (t.name.equalsIgnoreCase(name)) return t;
        return null;
    }

    public static boolean tagTaken(String tag, UUID except) {
        String k = tag.toLowerCase(Locale.ROOT);
        for (Team t : TEAMS.values()) if (!t.id.equals(except) && t.tag != null && t.tag.toLowerCase(Locale.ROOT).equals(k)) return true;
        return false;
    }

    // ---------- writing (TeamService only) ----------

    static void put(Team t) {
        TEAMS.put(t.id, t);
        for (UUID m : t.members.keySet()) BY_PLAYER.put(m, t.id);
        markDirty();
    }

    static void remove(Team t) {
        TEAMS.remove(t.id);
        for (UUID m : t.members.keySet()) BY_PLAYER.remove(m);
        for (Team o : TEAMS.values()) {
            o.allies.remove(t.id);
            o.allyRequests.remove(t.id);
        }
        markDirty();
    }

    static void link(UUID player, Team t) {
        BY_PLAYER.put(player, t.id);
        markDirty();
    }

    static void unlink(UUID player) {
        BY_PLAYER.remove(player);
        markDirty();
    }
}
