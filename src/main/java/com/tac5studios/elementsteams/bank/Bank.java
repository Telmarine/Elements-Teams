package com.tac5studios.elementsteams.bank;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Team bank. The money lives in Elements: Vault (a named account per team); Teams keeps a record of every
 * deposit and withdrawal in world/elements_teams/bank/<team>.json so it can pay people back on disband:
 *  - each depositor's net amount = their deposits minus their withdrawals
 *  - bank holds at least the total of net amounts: everyone gets their net back, the rest is split evenly between members
 *  - bank holds less: the whole balance is split evenly between members
 * Payments to offline players that the economy can't make are kept in pending.json and paid when they join.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class Bank {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** One line of the record. */
    public static final class Entry {
        public UUID player;
        public String type; // "deposit" or "withdraw"
        public String amount;
        public String currency;
        public long time;

        @SuppressWarnings("unused") // used by Gson
        Entry() {}

        Entry(UUID player, String type, BigInteger amount, String currency) {
            this.player = player;
            this.type = type;
            this.amount = amount.toString();
            this.currency = currency;
            this.time = System.currentTimeMillis();
        }

        public BigInteger value() {
            try {
                return new BigInteger(amount);
            } catch (RuntimeException e) {
                return BigInteger.ZERO;
            }
        }
    }

    private Bank() {}

    // ---------- state ----------

    /** True when the bank switch is on and an economy that supports team accounts is running. */
    public static boolean available() {
        if (!Features.on(Features.TEAMS, Features.BANK)) return false;
        if (!ModList.get().isLoaded("elements_vault")) return false;
        try {
            return VaultBridge.ready();
        } catch (LinkageError e) {
            return false;
        }
    }

    public static String format(BigInteger amount) {
        return VaultBridge.format(amount);
    }

    public static BigInteger balance(Team t) {
        return available() ? VaultBridge.balance(t.id) : BigInteger.ZERO;
    }

    // ---------- player actions ----------

    public static String deposit(ServerPlayer p, String text) {
        if (!available()) return "bank.unavailable";
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        if (!t.can(p.getUUID(), TeamPerm.BANK_DEPOSIT)) return "error.no_rank_permission";
        Optional<BigInteger> amt = VaultBridge.parse(text);
        if (amt.isEmpty() || amt.get().signum() <= 0) return "bank.bad_amount";
        String err = VaultBridge.deposit(p.getUUID(), t.id, amt.get());
        if (err != null) return err;
        record(t, new Entry(p.getUUID(), "deposit", amt.get(), VaultBridge.currencyId()));
        com.tac5studios.elementsteams.progress.Levels.check(t);
        TeamService.tell(t, "bank.deposited", "player", p.getGameProfile().getName(), "amount", format(amt.get()),
                "balance", format(balance(t)));
        return null;
    }

    public static String withdraw(ServerPlayer p, String text) {
        if (!available()) return "bank.unavailable";
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return "error.not_in_team";
        if (!t.can(p.getUUID(), TeamPerm.BANK_WITHDRAW)) return "error.no_rank_permission";
        Optional<BigInteger> amt = VaultBridge.parse(text);
        if (amt.isEmpty() || amt.get().signum() <= 0) return "bank.bad_amount";
        String err = VaultBridge.withdraw(t.id, p.getUUID(), amt.get());
        if (err != null) return err;
        record(t, new Entry(p.getUUID(), "withdraw", amt.get(), VaultBridge.currencyId()));
        com.tac5studios.elementsteams.progress.Levels.check(t);
        TeamService.tell(t, "bank.withdrew", "player", p.getGameProfile().getName(), "amount", format(amt.get()),
                "balance", format(balance(t)));
        return null;
    }

    // ---------- record ----------

    private static Path dir() {
        return TeamStore.folder().resolve("bank");
    }

    private static Path file(UUID team) {
        return dir().resolve(team + ".json");
    }

    public static List<Entry> history(Team t) {
        Path f = file(t.id);
        if (!Files.exists(f)) return new ArrayList<>();
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            List<Entry> l = GSON.fromJson(r, new TypeToken<List<Entry>>() {}.getType());
            return l == null ? new ArrayList<>() : l;
        } catch (Exception e) {
            ElementsTeams.LOGGER.error("[Teams] Could not read bank record {}.", f, e);
            return new ArrayList<>();
        }
    }

    private static void record(Team t, Entry e) {
        List<Entry> l = history(t);
        l.add(e);
        write(file(t.id), l);
    }

    private static void write(Path f, Object data) {
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, w);
            }
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            ElementsTeams.LOGGER.error("[Teams] Could not write {}.", f, ex);
        }
    }

    // ---------- disband ----------

    /** Pays the bank out before the team is removed. Logged to the console and kept in the team's record file. */
    public static void onDisband(Team t, List<UUID> members) {
        if (!available()) return;
        BigInteger balance = VaultBridge.balance(t.id);
        List<Entry> log = history(t);
        if (balance.signum() <= 0) {
            VaultBridge.delete(t.id);
            return;
        }
        Map<UUID, BigInteger> pay = new LinkedHashMap<>();
        if (Features.on(Features.BANK_REFUND)) {
            String cur = VaultBridge.currencyId();
            Map<UUID, BigInteger> net = new LinkedHashMap<>();
            for (Entry e : log) {
                if (e.player == null || !cur.equals(e.currency)) continue;
                BigInteger v = "deposit".equals(e.type) ? e.value() : e.value().negate();
                net.merge(e.player, v, BigInteger::add);
            }
            net.values().removeIf(v -> v.signum() <= 0);
            BigInteger owed = net.values().stream().reduce(BigInteger.ZERO, BigInteger::add);
            if (balance.compareTo(owed) >= 0) {
                pay.putAll(net);
                split(pay, members, balance.subtract(owed));
            } else {
                split(pay, members, balance);
            }
        } else {
            split(pay, members, balance);
        }

        List<Entry> pending = pending();
        for (Map.Entry<UUID, BigInteger> e : pay.entrySet()) {
            if (e.getValue().signum() <= 0) continue;
            String err = VaultBridge.withdraw(t.id, e.getKey(), e.getValue());
            String name = TeamService.nameOf(e.getKey());
            if (err == null) {
                ElementsTeams.LOGGER.info("[Teams] Disband of {}: paid {} to {}.", t.name, format(e.getValue()), name);
                log.add(new Entry(e.getKey(), "payout", e.getValue(), VaultBridge.currencyId()));
                ServerPlayer p = TeamService.online(e.getKey());
                if (p != null) Msg.send(p, "bank.payout", "amount", format(e.getValue()), "team", t.name);
            } else {
                ElementsTeams.LOGGER.info("[Teams] Disband of {}: {} for {} kept for when they join ({}).", t.name, format(e.getValue()), name, err);
                pending.add(new Entry(e.getKey(), "pending:" + t.id, e.getValue(), VaultBridge.currencyId()));
            }
        }
        write(file(t.id), log);
        write(dir().resolve("pending.json"), pending);
        // Whatever couldn't be paid stays in the team account until the player joins; delete only when it's empty.
        if (VaultBridge.balance(t.id).signum() <= 0) VaultBridge.delete(t.id);
    }

    /** Splits an amount evenly between members; the smallest-unit remainder goes to the first members in the list. */
    private static void split(Map<UUID, BigInteger> pay, List<UUID> members, BigInteger amount) {
        if (members.isEmpty() || amount.signum() <= 0) return;
        BigInteger n = BigInteger.valueOf(members.size());
        BigInteger each = amount.divide(n);
        int rest = amount.mod(n).intValue();
        for (int i = 0; i < members.size(); i++) {
            BigInteger v = each.add(i < rest ? BigInteger.ONE : BigInteger.ZERO);
            pay.merge(members.get(i), v, BigInteger::add);
        }
    }

    private static List<Entry> pending() {
        Path f = dir().resolve("pending.json");
        if (!Files.exists(f)) return new ArrayList<>();
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            List<Entry> l = GSON.fromJson(r, new TypeToken<List<Entry>>() {}.getType());
            return l == null ? new ArrayList<>() : l;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || TeamStore.folder() == null || !available()) return;
        List<Entry> pending = pending();
        if (pending.isEmpty()) return;
        boolean changed = false;
        for (var it = pending.iterator(); it.hasNext(); ) {
            Entry en = it.next();
            if (!p.getUUID().equals(en.player) || en.type == null || !en.type.startsWith("pending:")) continue;
            UUID team;
            try {
                team = UUID.fromString(en.type.substring(8));
            } catch (IllegalArgumentException ex) {
                continue;
            }
            if (VaultBridge.withdraw(team, p.getUUID(), en.value()) == null) {
                Msg.send(p, "bank.payout_late", "amount", format(en.value()));
                ElementsTeams.LOGGER.info("[Teams] Paid {} to {} from a disbanded team.", format(en.value()), p.getGameProfile().getName());
                it.remove();
                changed = true;
                if (VaultBridge.balance(team).signum() <= 0) VaultBridge.delete(team);
            }
        }
        if (changed) write(dir().resolve("pending.json"), pending);
    }
}
