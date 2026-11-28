package com.tac5studios.elementsteams.bank;

import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsvault.Account;
import com.tac5studios.elementsvault.Cause;
import com.tac5studios.elementsvault.Currency;
import com.tac5studios.elementsvault.EconomyAPI;
import com.tac5studios.elementsvault.EconomyService;
import com.tac5studios.elementsvault.Result;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.Optional;
import java.util.UUID;

/**
 * The only class that touches Elements: Vault. It's only loaded when Vault is installed,
 * so Teams runs fine without it. The team bank is a named account: Account(teamId, "team_bank", currency).
 */
final class VaultBridge {

    static final String ACCOUNT = "team_bank";

    private VaultBridge() {}

    private static EconomyService service() {
        return EconomyAPI.get().orElse(null);
    }

    static Currency currency() {
        EconomyService s = service();
        if (s == null) return null;
        String id = Settings.bankCurrency();
        if (!id.isBlank()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null) {
                Optional<Currency> c = s.currency(rl);
                if (c.isPresent()) return c.get();
            }
        }
        return s.primaryCurrency();
    }

    /** True when there is an economy and its currency can hold team accounts. */
    static boolean ready() {
        EconomyService s = service();
        Currency c = currency();
        return s != null && c != null && s.supportsAccounts(c);
    }

    static String currencyId() {
        Currency c = currency();
        return c == null ? "" : c.id().toString();
    }

    private static Account team(UUID team) {
        return new Account(team, ACCOUNT, currency());
    }

    private static Cause cause(String why) {
        return Cause.plugin("elements_teams").withReason(why);
    }

    static Optional<BigInteger> parse(String text) {
        Currency c = currency();
        return c == null ? Optional.empty() : c.parse(text);
    }

    static String format(BigInteger amount) {
        Currency c = currency();
        return c == null ? amount.toString() : c.format(amount).getString();
    }

    private static boolean ensure(UUID team) {
        EconomyService s = service();
        Account a = team(team);
        if (s.hasAccount(a)) return true;
        return s.createAccount(a, cause("team bank opened")).success();
    }

    static BigInteger balance(UUID team) {
        EconomyService s = service();
        if (s == null) return BigInteger.ZERO;
        Account a = team(team);
        if (!s.hasAccount(a)) return BigInteger.ZERO;
        return s.balance(a).amount();
    }

    /** Player -> team. Returns null when it worked, else a messages.toml key. */
    static String deposit(UUID player, UUID team, BigInteger amount) {
        EconomyService s = service();
        if (s == null || !ensure(team)) return "bank.unavailable";
        Currency c = currency();
        if (c == null) return "bank.unavailable";
        Result r = s.transfer(Account.of(player, c), team(team), c.of(amount), cause("team bank deposit"));
        if (r.success()) return null;
        return r.reason() == Result.Reason.INSUFFICIENT_FUNDS ? "bank.not_enough_player" : "bank.failed";
    }

    /** Team -> player. Returns null when it worked, else a messages.toml key. */
    static String withdraw(UUID team, UUID player, BigInteger amount) {
        EconomyService s = service();
        if (s == null || !ensure(team)) return "bank.unavailable";
        Currency c = currency();
        if (c == null) return "bank.unavailable";
        Result r = s.transfer(team(team), Account.of(player, c), c.of(amount), cause("team bank withdraw"));
        if (r.success()) return null;
        return r.reason() == Result.Reason.INSUFFICIENT_FUNDS ? "bank.not_enough_team" : "bank.failed";
    }

    static void delete(UUID team) {
        EconomyService s = service();
        if (s != null && s.hasAccount(team(team))) s.deleteAccount(team(team), cause("team disbanded"));
    }
}
