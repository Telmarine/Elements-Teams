package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.PagedMenu;
import com.tac5studios.elementsteams.ui.TextInput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Every member as a head. Click a lower-ranked member to promote, demote or kick them. */
final class MembersMenu extends PagedMenu<UUID> {

    private final UUID teamId;

    MembersMenu(UUID teamId) {
        super(Msg.menu("menu.members"), Layout.SLOTS);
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
    protected List<UUID> entries() {
        Team t = team();
        return t == null ? List.of() : t.sortedMembers();
    }

    @Override
    protected void drawEntry(UUID m, int slot) {
        Team t = team();
        if (t == null) return;
        boolean online = TeamService.online(m) != null;
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.menu("menu.member_rank", "rank", t.rankName(m)));
        lore.add(Msg.menu(online ? "menu.member_online" : "menu.member_offline"));
        lore.add(Msg.menu("menu.member_joined", "date", new SimpleDateFormat("yyyy-MM-dd").format(new Date(t.members.get(m).joined))));
        boolean canManage = !m.equals(viewer.getUUID()) && t.level(m) > t.level(viewer.getUUID())
                && (t.can(viewer.getUUID(), TeamPerm.KICK) || t.can(viewer.getUUID(), TeamPerm.PROMOTE)
                || viewer.getUUID().equals(t.leader()));
        if (canManage) lore.add(Msg.menu("menu.click_manage"));
        set(slot, Button.of(TeamMenu.head(m, Msg.menu("menu.member_name", "player", TeamService.nameOf(m)), lore),
                (p, c) -> {
                    if (canManage) new MemberMenu(teamId, m).open(p);
                }));
    }

    @Override
    protected void drawNav() {
        navButton(0, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> TeamMenu.show(p)));
        Team t = team();
        if (t != null && t.can(viewer.getUUID(), TeamPerm.INVITE)) {
            navButton(1, Button.of(Icons.named(Items.WRITABLE_BOOK, Msg.menu("menu.invite"), List.of(Msg.menu("menu.invite_lore"))),
                    (p, c) -> TextInput.ask(p, Msg.menu("menu.invite_prompt"), "", (q, name) -> {
                        ServerPlayer to = q.server.getPlayerList().getPlayerByName(name.trim());
                        if (to == null) {
                            Msg.send(q, "error.player_offline");
                            return;
                        }
                        q.server.getCommands().performPrefixedCommand(q.createCommandSourceStack(), "team invite " + to.getGameProfile().getName());
                        open(q);
                    }, this::open)));
        }
    }
}
