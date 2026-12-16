package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamRank;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import com.tac5studios.elementsteams.ui.TextInput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Leader only: the team's ranks, highest first. Click one to edit it. */
final class RanksMenu extends Menu {

    private final UUID teamId;

    RanksMenu(UUID teamId) {
        super(3, Msg.menu("menu.ranks"));
        this.teamId = teamId;
    }

    private Team team() {
        return TeamStore.get(teamId);
    }

    @Override
    protected boolean stillValid(Player player) {
        Team t = team();
        return t != null && player.getUUID().equals(t.leader());
    }

    @Override
    protected void draw() {
        Team t = team();
        if (t == null) return;
        int slot = 0;
        for (TeamRank r : t.ranks) {
            if (slot > 17) break;
            List<Component> lore = new ArrayList<>();
            if (r.isLeader()) lore.add(Msg.menu("menu.rank_leader_lore"));
            else {
                for (TeamPerm p : TeamPerm.values()) if (p.shown() && r.can(p)) lore.add(Msg.menu("menu.rank_perm_line", "perm", p.label()));
                if (lore.isEmpty()) lore.add(Msg.menu("menu.rank_no_perms"));
                lore.add(Msg.menu("menu.click_edit"));
            }
            set(slot++, Button.of(Icons.named(r.isLeader() ? Items.GOLDEN_HELMET : Items.NAME_TAG, Msg.menu("menu.rank_name", "rank", r.name), lore),
                    (p, c) -> {
                        if (!r.isLeader()) new RankEditMenu(teamId, r.id).open(p);
                    }));
        }
        set(22, Button.of(Icons.named(Items.LIME_DYE, Msg.menu("menu.rank_add"), List.of(Msg.menu("menu.rank_add_lore"))),
                (p, c) -> TextInput.ask(p, Msg.menu("menu.rank_add_prompt"), "", (q, name) -> {
                    Team now = team();
                    if (now == null) return;
                    String err = TeamService.addRank(now, name);
                    if (err != null) Msg.send(q, err);
                    open(q);
                }, this::open)));
        set(18, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> TeamMenu.show(p)));
        fillRow(2);
    }
}
