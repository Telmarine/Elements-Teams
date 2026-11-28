package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.ConfirmMenu;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import com.tac5studios.elementsteams.ui.TextInput;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;

/** Allies (row 1), requests from other teams (row 2), and asking a new team. */
final class AlliesMenu extends Menu {

    private final UUID teamId;

    AlliesMenu(UUID teamId) {
        super(4, Msg.menu("menu.allies"));
        this.teamId = teamId;
    }

    private Team team() {
        return TeamStore.get(teamId);
    }

    @Override
    protected boolean stillValid(Player player) {
        Team t = team();
        return t != null && t.members.containsKey(player.getUUID());
    }

    @Override
    protected void draw() {
        Team t = team();
        if (t == null || viewer == null) return;
        boolean manage = t.can(viewer.getUUID(), TeamPerm.MANAGE_ALLIES);
        int slot = 0;
        for (UUID a : t.allies) {
            Team at = TeamStore.get(a);
            if (at == null || slot > 8) continue;
            set(slot++, Button.of(Icons.named(Items.SHIELD, Msg.menu("menu.ally_name", "tag", at.coloredTag(), "team", at.name),
                            manage ? List.of(Msg.menu("menu.click_unally")) : List.of()),
                    (p, c) -> {
                        if (!manage) return;
                        ConfirmMenu.ask(p, Icons.named(Items.SHIELD, Msg.menu("menu.unally")), List.of(Msg.menu("menu.unally_confirm", "team", at.name)),
                                q -> {
                                    String err = TeamService.unally(q.getUUID(), at);
                                    if (err != null) Msg.send(q, err);
                                    open(q);
                                }, this::open);
                    }));
        }
        slot = 9;
        for (UUID r : t.allyRequests) {
            Team rt = TeamStore.get(r);
            if (rt == null || slot > 17) continue;
            set(slot++, Button.of(Icons.named(Items.WRITABLE_BOOK, Msg.menu("menu.ally_request", "tag", rt.coloredTag(), "team", rt.name),
                            manage ? List.of(Msg.menu("menu.click_accept")) : List.of()),
                    (p, c) -> {
                        if (!manage) return;
                        String err = TeamService.ally(p.getUUID(), rt);
                        if (err != null) Msg.send(p, err);
                        refresh();
                    }));
        }
        if (manage) {
            set(31, Button.of(Icons.named(Items.LIME_DYE, Msg.menu("menu.ally_ask"),
                            List.of(Msg.menu("menu.ally_ask_lore", "count", t.allies.size(), "max", Settings.maxAllies()))),
                    (p, c) -> TextInput.ask(p, Msg.menu("menu.ally_ask_prompt"), "", (q, name) -> {
                        String err = TeamService.ally(q.getUUID(), TeamStore.byName(name.trim()));
                        if (err != null) Msg.send(q, err);
                        open(q);
                    }, this::open)));
        }
        set(27, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> TeamMenu.show(p)));
        for (int row = 0; row < rows(); row++) fillRow(row);
    }
}
