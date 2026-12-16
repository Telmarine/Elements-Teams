package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.bank.Bank;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import com.tac5studios.elementsteams.ui.TextInput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Team bank: balance, deposit, withdraw, last entries. */
final class BankMenu extends Menu {

    private final UUID teamId;

    BankMenu(UUID teamId) {
        super(3, Msg.menu("menu.bank"));
        this.teamId = teamId;
    }

    private Team team() {
        return TeamStore.get(teamId);
    }

    @Override
    protected boolean stillValid(Player player) {
        Team t = team();
        return t != null && t.members.containsKey(player.getUUID()) && Bank.available();
    }

    @Override
    protected void draw() {
        Team t = team();
        if (t == null || viewer == null || !Bank.available()) return;
        set(4, Button.display(Icons.named(Items.GOLD_BLOCK, Msg.menu("menu.bank_balance", "balance", Bank.format(Bank.balance(t))))));
        if (t.can(viewer.getUUID(), TeamPerm.BANK_DEPOSIT)) {
            set(11, Button.of(Icons.named(Items.LIME_DYE, Msg.menu("menu.deposit")),
                    (p, c) -> TextInput.ask(p, Msg.menu("menu.amount_prompt"), "", (q, amt) -> {
                        String err = Bank.deposit(q, amt.trim());
                        if (err != null) Msg.send(q, err);
                        open(q);
                    }, this::open)));
        }
        if (t.can(viewer.getUUID(), TeamPerm.BANK_WITHDRAW)) {
            set(15, Button.of(Icons.named(Items.ORANGE_DYE, Msg.menu("menu.withdraw")),
                    (p, c) -> TextInput.ask(p, Msg.menu("menu.amount_prompt"), "", (q, amt) -> {
                        String err = Bank.withdraw(q, amt.trim());
                        if (err != null) Msg.send(q, err);
                        open(q);
                    }, this::open)));
        }
        List<Bank.Entry> h = Bank.history(t);
        List<Component> lines = new ArrayList<>();
        SimpleDateFormat df = new SimpleDateFormat("MM-dd HH:mm");
        for (int i = h.size() - 1; i >= 0 && lines.size() < 10; i--) {
            Bank.Entry e = h.get(i);
            String key = "deposit".equals(e.type) ? "menu.history_deposit" : "withdraw".equals(e.type) ? "menu.history_withdraw" : null;
            if (key == null) continue;
            lines.add(Msg.menu(key, "date", df.format(new Date(e.time)), "player", TeamService.nameOf(e.player), "amount", Bank.format(e.value())));
        }
        if (lines.isEmpty()) lines.add(Msg.menu("menu.history_empty"));
        set(13, Button.display(Icons.named(Items.BOOK, Msg.menu("menu.history"), lines)));
        set(18, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> TeamMenu.show(p)));
        for (int row = 0; row < rows(); row++) fillRow(row);
    }
}
