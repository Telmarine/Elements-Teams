package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.progress.Levels;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.PagedMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Every team, for players without one: open teams join on click, invite-only teams get a join request. */
final class TeamListMenu extends PagedMenu<UUID> {

    TeamListMenu() {
        super(Msg.menu("menu.list_title"), Layout.SLOTS);
    }

    @Override
    protected List<UUID> entries() {
        List<Team> all = new ArrayList<>(TeamStore.all());
        all.sort(Comparator.<Team>comparingInt(t -> t.members.size()).reversed().thenComparing(t -> t.name.toLowerCase(Locale.ROOT)));
        List<UUID> out = new ArrayList<>();
        for (Team t : all) out.add(t.id);
        return out;
    }

    @Override
    protected Component emptyText() {
        return Msg.menu("menu.list_empty");
    }

    @Override
    protected void drawEntry(UUID id, int slot) {
        Team t = TeamStore.get(id);
        if (t == null || viewer == null) return;
        boolean open = t.open && Features.on(Features.OPEN_JOIN);
        boolean full = t.members.size() >= TeamService.maxMembers(t);
        boolean blocked = t.blocked.contains(viewer.getUUID());
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.menu("menu.info_leader", "player", t.leader() == null ? "-" : TeamService.nameOf(t.leader())));
        lore.add(Msg.menu("menu.info_members", "count", t.members.size(), "max", TeamService.maxMembers(t)));
        if (Levels.on()) lore.add(Msg.menu("menu.level_lore", "level", Levels.of(t), "max", Levels.max()));
        lore.add(Msg.menu("menu.info_join", "mode", Msg.raw(open ? "team.open" : "team.invite_only")));
        if (!blocked && !full) {
            if (open) lore.add(Msg.menu("menu.click_join"));
            else if (TeamService.requestsOn()) lore.add(Msg.menu(t.requests.containsKey(viewer.getUUID()) ? "menu.requested" : "menu.click_request"));
        } else if (full) {
            lore.add(Msg.menu("menu.team_full"));
        }
        set(slot, Button.of(Icons.named(open ? Items.LIME_BANNER : Items.WHITE_BANNER, Msg.menu("menu.open_team", "team", t.name, "tag", t.coloredTag()), lore),
                (p, c) -> click(p, t)));
    }

    private void click(ServerPlayer p, Team t) {
        if (TeamStore.get(t.id) == null) return;
        boolean open = t.open && Features.on(Features.OPEN_JOIN);
        if (!open && !TeamService.requestsOn()) return;
        String err = TeamService.request(p, t);
        if (err != null) {
            Msg.send(p, err);
            refresh();
            return;
        }
        if (TeamStore.of(p.getUUID()) != null) {
            TeamMenu.show(p);
            return;
        }
        Msg.send(p, "request.sent", "team", t.name);
        refresh();
    }

    @Override
    protected void drawNav() {
        navButton(0, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> TeamMenu.show(p)));
    }
}
