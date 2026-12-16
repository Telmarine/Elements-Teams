package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamRank;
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

/** Edit one rank: permissions, name, order, delete. */
final class RankEditMenu extends Menu {

    private final UUID teamId;
    private final String rankId;

    RankEditMenu(UUID teamId, String rankId) {
        super(4, Msg.menu("menu.rank_edit_title"));
        this.teamId = teamId;
        this.rankId = rankId;
    }

    private Team team() {
        return TeamStore.get(teamId);
    }

    @Override
    protected boolean stillValid(Player player) {
        Team t = team();
        return t != null && player.getUUID().equals(t.leader()) && t.rank(rankId) != null;
    }

    @Override
    protected void draw() {
        Team t = team();
        if (t == null) return;
        TeamRank r = t.rank(rankId);
        if (r == null) return;
        set(4, Button.display(Icons.named(Items.NAME_TAG, Msg.menu("menu.rank_name", "rank", r.name))));
        int slot = 9;
        for (TeamPerm p : TeamPerm.values()) {
            if (!p.shown()) continue;
            boolean on = r.can(p);
            set(slot++, Button.of(Icons.named(on ? Items.LIME_DYE : Items.GRAY_DYE,
                            Msg.menu(on ? "menu.perm_on" : "menu.perm_off", "perm", p.label()),
                            List.of(Msg.menu("menu.perm_desc", "text", p.description()), Msg.menu("menu.click_toggle"))),
                    (pl, c) -> {
                        TeamService.togglePerm(r, p);
                        refresh();
                    }));
        }
        set(27, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> new RanksMenu(teamId).open(p)));
        set(29, Button.of(Icons.named(Items.WRITABLE_BOOK, Msg.menu("menu.rank_rename")),
                (p, c) -> TextInput.ask(p, Msg.menu("menu.rank_rename_prompt"), r.name, (q, name) -> {
                    Team now = team();
                    TeamRank rr = now == null ? null : now.rank(rankId);
                    if (rr == null) return;
                    String err = TeamService.renameRank(now, rr, name);
                    if (err != null) Msg.send(q, err);
                    open(q);
                }, this::open)));
        set(30, Button.of(Icons.named(Items.SPECTRAL_ARROW, Msg.menu("menu.rank_up")), (p, c) -> {
            TeamService.moveRank(t, r, true);
            refresh();
        }));
        set(31, Button.of(Icons.named(Items.TIPPED_ARROW, Msg.menu("menu.rank_down")), (p, c) -> {
            TeamService.moveRank(t, r, false);
            refresh();
        }));
        set(35, Button.of(Icons.named(Items.BARRIER, Msg.menu("menu.rank_delete"), List.of(Msg.menu("menu.rank_delete_lore"))),
                (p, c) -> ConfirmMenu.ask(p, Icons.named(Items.BARRIER, Msg.menu("menu.rank_delete")),
                        List.of(Msg.menu("menu.rank_delete_confirm", "rank", r.name)),
                        q -> {
                            Team now = team();
                            TeamRank rr = now == null ? null : now.rank(rankId);
                            if (rr != null) {
                                String err = TeamService.deleteRank(now, rr);
                                if (err != null) Msg.send(q, err);
                            }
                            new RanksMenu(teamId).open(q);
                        }, this::open)));
        for (int row = 0; row < rows(); row++) fillRow(row);
    }
}
