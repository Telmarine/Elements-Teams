package com.tac5studios.elementsteams.chest;

import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One shared chest per team, saved in world/elements_teams/chests/<team id>.json.
 * It always holds 54 slots; settings.toml [chest] rows decides how many rows players see.
 * On disband the contents go to the leader (into their inventory, the rest dropped at their feet).
 * A leader who is offline gets them the next time they join.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class TeamChest {

    private static final int SLOTS = 54;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Map<UUID, Box> OPEN = new HashMap<>();
    private static int timer;

    private TeamChest() {}

    /** A team's chest; remembers when it changed so it's saved on the next timer. */
    private static final class Box extends SimpleContainer {
        boolean dirty;

        Box() {
            super(SLOTS);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            dirty = true;
        }
    }

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.CHEST);
    }

    private static Path folder() {
        return TeamStore.folder() == null ? null : TeamStore.folder().resolve("chests");
    }

    @SuppressWarnings("resource") // the server belongs to Minecraft and is never closed here
    private static HolderLookup.Provider registries() {
        MinecraftServer s = TeamStore.server();
        return s == null ? null : s.registryAccess();
    }

    /** Opens the team chest. Returns a messages.toml error key, or null when it opened. */
    public static String open(ServerPlayer p) {
        if (!on()) return "error.feature_off";
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        if (!t.can(p.getUUID(), TeamPerm.USE_CHEST)) return "error.no_rank_permission";
        Box box = box(t.id);
        if (box == null) return "chest.failed";
        int rows = Settings.chestRows();
        UUID teamId = t.id;
        p.openMenu(new SimpleMenuProvider((id, inv, who) -> new Menu(type(rows), id, inv, box, rows, teamId),
                Msg.menu("chest.title", "team", t.name)));
        return null;
    }

    /** Closes when the player leaves the team, loses the permission or the chest is switched off. */
    private static final class Menu extends ChestMenu {
        private final UUID teamId;

        Menu(MenuType<?> type, int id, Inventory inv, Box box, int rows, UUID teamId) {
            super(type, id, inv, box, rows);
            this.teamId = teamId;
        }

        @Override
        public boolean stillValid(@Nonnull Player player) {
            Team t = TeamStore.get(teamId);
            return on() && t != null && t.members.containsKey(player.getUUID()) && t.can(player.getUUID(), TeamPerm.USE_CHEST);
        }
    }

    private static MenuType<?> type(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    // ---------- storage ----------

    private static Box box(UUID team) {
        Box b = OPEN.get(team);
        if (b != null) return b;
        Path dir = folder();
        HolderLookup.Provider reg = registries();
        if (dir == null || reg == null) return null;
        b = new Box();
        Path f = dir.resolve(team + ".json");
        if (Files.exists(f)) {
            try {
                read(f, b, reg);
            } catch (IOException | RuntimeException ex) {
                // Never hand out an empty chest over a file we couldn't read: saving it would wipe the items.
                ElementsTeams.LOGGER.error("[Teams] Could not read team chest {}.", f, ex);
                return null;
            }
        }
        b.dirty = false;
        OPEN.put(team, b);
        return b;
    }

    private static void write(UUID team, Box b) {
        Path dir = folder();
        if (dir != null && write(dir.resolve(team + ".json"), b)) b.dirty = false;
    }

    /** Fills the container from a file: a list of { slot, item }. Items that no longer exist are skipped. */
    private static void read(Path file, SimpleContainer into, HolderLookup.Provider reg) throws IOException {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(r);
            if (!root.isJsonArray()) return;
            var ops = reg.createSerializationContext(JsonOps.INSTANCE);
            for (JsonElement e : root.getAsJsonArray()) {
                if (!e.isJsonObject()) continue;
                JsonObject o = e.getAsJsonObject();
                int slot = o.has("slot") ? o.get("slot").getAsInt() : -1;
                if (slot < 0 || slot >= into.getContainerSize() || !o.has("item")) continue;
                ItemStack.CODEC.parse(ops, o.get("item")).resultOrPartial(err ->
                        ElementsTeams.LOGGER.warn("[Teams] Skipped an item in {}: {}", file.getFileName(), err)).ifPresent(s -> into.setItem(slot, s));
            }
        }
    }

    /** Writes the items to a file (through a .tmp copy so a crash never leaves half a file). */
    private static boolean write(Path file, SimpleContainer b) {
        HolderLookup.Provider reg = registries();
        if (reg == null) return false;
        try {
            Files.createDirectories(file.getParent());
            var ops = reg.createSerializationContext(JsonOps.INSTANCE);
            JsonArray out = new JsonArray();
            for (int i = 0; i < b.getContainerSize(); i++) {
                ItemStack s = b.getItem(i);
                if (s.isEmpty()) continue;
                JsonElement item = ItemStack.CODEC.encodeStart(ops, s).getOrThrow();
                JsonObject o = new JsonObject();
                o.addProperty("slot", i);
                o.add("item", item);
                out.add(o);
            }
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(out, w);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException | RuntimeException ex) {
            ElementsTeams.LOGGER.error("[Teams] Could not save {}.", file, ex);
            return false;
        }
    }

    private static void saveAll() {
        OPEN.forEach((id, b) -> {
            if (b.dirty) write(id, b);
        });
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (OPEN.isEmpty() || ++timer < 200) return;
        timer = 0;
        saveAll();
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        saveAll();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        OPEN.clear();
    }

    // ---------- disband ----------

    /** Hands the chest to {@code to} (or keeps it for them until they join) and deletes the team's file. */
    @SuppressWarnings("resource") // the server belongs to Minecraft and is never closed here
    public static void onDisband(Team t, UUID to) {
        Box b = box(t.id);
        Path dir = folder();
        if (b == null || dir == null) return;
        for (ServerPlayer p : TeamStore.server().getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof Menu m && m.teamId.equals(t.id)) p.closeContainer();
        }
        OPEN.remove(t.id);
        if (!b.isEmpty()) {
            ServerPlayer p = to == null ? null : TeamService.online(to);
            if (p != null) {
                give(p, b);
                Msg.send(p, "chest.handed_over", "team", t.name);
            } else if (to == null || !keep(to, b)) {
                // Nobody to give it to: the file stays in chests/ so staff can still get the items back.
                if (b.dirty) write(t.id, b);
                ElementsTeams.LOGGER.warn("[Teams] Team {} was disbanded with items in its chest; kept in chests/{}.json.", t.name, t.id);
                return;
            }
        }
        try {
            Files.deleteIfExists(dir.resolve(t.id + ".json"));
        } catch (IOException ex) {
            ElementsTeams.LOGGER.warn("[Teams] Could not delete the team chest file of {}: {}", t.name, ex.toString());
        }
    }

    private static void give(ServerPlayer p, SimpleContainer from) {
        for (int i = 0; i < from.getContainerSize(); i++) {
            ItemStack s = from.removeItemNoUpdate(i);
            if (s.isEmpty()) continue;
            if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
        }
    }

    /** Pending chest contents for an offline leader: chests/pending/<player>_<time>.json. */
    private static boolean keep(UUID player, Box b) {
        Path dir = folder();
        return dir != null && write(dir.resolve("pending").resolve(player + "_" + System.currentTimeMillis() + ".json"), b);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Path dir = folder();
        HolderLookup.Provider reg = registries();
        if (dir == null || reg == null) return;
        Path pending = dir.resolve("pending");
        if (!Files.isDirectory(pending)) return;
        try (var files = Files.list(pending)) {
            for (Path f : files.filter(x -> x.getFileName().toString().startsWith(p.getUUID() + "_")).toList()) {
                SimpleContainer c = new SimpleContainer(SLOTS);
                read(f, c, reg);
                Files.delete(f);
                give(p, c);
                Msg.send(p, "chest.handed_over_late");
            }
        } catch (IOException | RuntimeException ex) {
            ElementsTeams.LOGGER.error("[Teams] Could not hand over a kept team chest to {}.", p.getGameProfile().getName(), ex);
        }
    }
}
