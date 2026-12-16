package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.perms.Perm;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import com.tac5studios.elementsteams.ui.TextInput;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** /team for a player without a team: create one, accept an invite, or join an open team. */
final class NoTeamMenu extends Menu {

    NoTeamMenu() {
        super(4, Msg.menu("menu.noteam_title"));
    }

    @Override
    protected void draw() {
        if (viewer == null) return;
        if (Features.on(Features.CREATE) && Perm.has(viewer, Perm.CREATE)) {
            set(4, Button.of(Icons.named(Items.WHITE_BANNER, Msg.menu("menu.create"), List.of(Msg.menu("menu.create_lore"))),
                    (p, c) -> TextInput.ask(p, Msg.menu("menu.create_prompt"), "", (q, name) -> {
                        String err = TeamService.create(q, name, null);
                        if (err != null) {
                            Msg.send(q, err);
                            return;
                        }
                        Team t = TeamStore.of(q.getUUID());
                        if (t != null) Msg.send(q, "team.created", "team", t.name, "tag", t.coloredTag());
                        TeamMenu.show(q);
                    }, TeamMenu::show)));
        }
        // Row 2: invites. Row 3: open teams.
        int slot = 9;
        for (Team t : TeamService.invitesFor(viewer.getUUID())) {
            if (slot > 17) break;
            set(slot++, Button.of(Icons.named(Items.WRITABLE_BOOK, Msg.menu("menu.invite_from", "team", t.name, "tag", t.coloredTag()),
                    List.of(Msg.menu("menu.click_join"))), (p, c) -> join(p, t)));
        }
        if (Features.on(Features.OPEN_JOIN)) {
            List<Team> open = new ArrayList<>();
            for (Team t : TeamStore.all()) if (t.open) open.add(t);
            slot = 18;
            for (Team t : open) {
                if (slot > 26) break;
                set(slot++, Button.of(Icons.named(Items.LIME_BANNER, Msg.menu("menu.open_team", "team", t.name, "tag", t.coloredTag()),
                        List.of(Msg.menu("menu.info_members", "count", t.members.size(), "max", TeamService.maxMembers(t)), Msg.menu("menu.click_join"))),
                        (p, c) -> join(p, t)));
            }
        }
        if (Features.on(Features.TEAM_LIST)) {
            set(31, Button.of(Icons.named(Items.COMPASS, Msg.menu("menu.browse"), List.of(Msg.menu("menu.browse_lore", "count", TeamStore.all().size()))),
                    (p, c) -> new TeamListMenu().open(p)));
        }
        for (int r = 0; r < rows(); r++) fillRow(r);
    }

    private void join(net.minecraft.server.level.ServerPlayer p, Team t) {
        String err = TeamService.join(p, t);
        if (err != null) Msg.send(p, err);
        else TeamMenu.show(p);
    }
}
