package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.ConfirmMenu;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;

/** One member: promote, demote, kick, make leader. */
final class MemberMenu extends Menu {

    private final UUID teamId, member;

    MemberMenu(UUID teamId, UUID member) {
        super(3, Msg.menu("menu.member_title", "player", TeamService.nameOf(member)));
        this.teamId = teamId;
        this.member = member;
    }

    private Team team() {
        return TeamStore.get(teamId);
    }

    @Override
    protected boolean stillValid(Player player) {
        Team t = team();
        return t != null && t.members.containsKey(player.getUUID()) && t.members.containsKey(member);
    }

    @Override
    protected void draw() {
        Team t = team();
        if (t == null || viewer == null || !t.members.containsKey(member)) return;
        UUID me = viewer.getUUID();
        set(4, Button.display(TeamMenu.head(member, Msg.menu("menu.member_name", "player", TeamService.nameOf(member)),
                List.of(Msg.menu("menu.member_rank", "rank", t.rankName(member))))));
        if (t.can(me, TeamPerm.PROMOTE)) {
            set(10, Button.of(Icons.named(Items.LIME_DYE, Msg.menu("menu.promote")), (p, c) -> act(p, TeamService.promote(me, member, true))));
            set(11, Button.of(Icons.named(Items.ORANGE_DYE, Msg.menu("menu.demote")), (p, c) -> act(p, TeamService.promote(me, member, false))));
        }
        if (t.can(me, TeamPerm.KICK)) {
            set(13, Button.of(Icons.named(Items.BARRIER, Msg.menu("menu.kick")),
                    (p, c) -> ConfirmMenu.ask(p, Icons.named(Items.BARRIER, Msg.menu("menu.kick")),
                            List.of(Msg.menu("menu.kick_confirm", "player", TeamService.nameOf(member))),
                            q -> {
                                String err = TeamService.kick(me, member);
                                if (err != null) Msg.send(q, err);
                                new MembersMenu(teamId).open(q);
                            }, this::open)));
        }
        if (me.equals(t.leader()) && Features.on(Features.TRANSFER)) {
            set(15, Button.of(Icons.named(Items.GOLDEN_HELMET, Msg.menu("menu.make_leader"), List.of(Msg.menu("menu.make_leader_lore"))),
                    (p, c) -> ConfirmMenu.ask(p, Icons.named(Items.GOLDEN_HELMET, Msg.menu("menu.make_leader")),
                            List.of(Msg.menu("menu.make_leader_confirm", "player", TeamService.nameOf(member))),
                            q -> {
                                String err = TeamService.transfer(me, member);
                                if (err != null) Msg.send(q, err);
                                TeamMenu.show(q);
                            }, this::open)));
        }
        set(18, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> new MembersMenu(teamId).open(p)));
        for (int r = 0; r < rows(); r++) fillRow(r);
    }

    private void act(ServerPlayer p, String err) {
        if (err != null) Msg.send(p, err);
        refresh();
    }
}
