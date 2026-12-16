package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.PagedMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Join requests: left-click accepts, right-click denies. */
final class RequestsMenu extends PagedMenu<UUID> {

    private final UUID teamId;

    RequestsMenu(UUID teamId) {
        super(Msg.menu("menu.requests"), Layout.SLOTS);
        this.teamId = teamId;
    }

    private Team team() {
        return TeamStore.get(teamId);
    }

    @Override
    protected boolean stillValid(Player player) {
        Team t = team();
        return t != null && t.can(player.getUUID(), TeamPerm.INVITE);
    }

    @Override
    protected List<UUID> entries() {
        Team t = team();
        return t == null ? List.of() : TeamService.requests(t);
    }

    @Override
    protected Component emptyText() {
        return Msg.menu("menu.requests_empty");
    }

    @Override
    protected void drawEntry(UUID u, int slot) {
        Team t = team();
        if (t == null) return;
        Long at = t.requests.get(u);
        set(slot, Button.of(TeamMenu.head(u, Msg.menu("menu.member_name", "player", TeamService.nameOf(u)), List.of(
                        Msg.menu("menu.requested_at", "date", new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(at == null ? 0 : at))),
                        Msg.menu(TeamService.online(u) != null ? "menu.member_online" : "menu.member_offline"),
                        Msg.menu("menu.click_accept"), Msg.menu("menu.right_deny"))),
                (p, c) -> {
                    String err = TeamService.answerRequest(p.getUUID(), u, !c.isRight());
                    if (err != null) Msg.send(p, err);
                    refresh();
                }));
    }

    @Override
    protected void drawNav() {
        navButton(0, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> new MembersMenu(teamId).open(p)));
    }
}
