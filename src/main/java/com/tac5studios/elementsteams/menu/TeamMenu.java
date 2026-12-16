package com.tac5studios.elementsteams.menu;

import com.mojang.authlib.GameProfile;
import com.tac5studios.elementsteams.bank.Bank;
import com.tac5studios.elementsteams.chat.TeamChat;
import com.tac5studios.elementsteams.chest.TeamChest;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.home.TeamHomes;
import com.tac5studios.elementsteams.progress.Levels;
import com.tac5studios.elementsteams.progress.Score;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.ConfirmMenu;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.List;
import java.util.UUID;

/** /team: the team's main menu (or the no-team menu for players without one). */
public final class TeamMenu extends Menu {

    private final UUID teamId;

    private TeamMenu(Team t) {
        super(4, Msg.menu("menu.main_title", "team", t.name));
        this.teamId = t.id;
    }

    public static void show(ServerPlayer p) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) new NoTeamMenu().open(p);
        else new TeamMenu(t).open(p);
    }

    Team team() {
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
        UUID me = viewer.getUUID();
        boolean leader = me.equals(t.leader());

        List<Component> info = new java.util.ArrayList<>(List.of(
                Msg.menu("menu.info_leader", "player", t.leader() == null ? "-" : TeamService.nameOf(t.leader())),
                Msg.menu("menu.info_members", "count", t.members.size(), "max", TeamService.maxMembers(t)),
                Msg.menu("menu.info_rank", "rank", t.rankName(me)),
                Msg.menu("menu.info_join", "mode", Msg.raw(t.open ? "team.open" : "team.invite_only"))));
        if (Features.on(Features.MOTD) && !t.motd.isEmpty()) {
            info.add(Msg.menu("menu.info_motd"));
            info.add(Msg.menu("menu.info_motd_line").append(com.tac5studios.elementsteams.util.Text.color(t.motd)));
        }
        set(4, Button.display(Icons.named(Items.WHITE_BANNER, Msg.menu("menu.info_name", "tag", t.coloredTag(), "team", t.name), info)));

        set(10, Button.of(head(me, Msg.menu("menu.members"), List.of(Msg.menu("menu.members_lore"))),
                (p, c) -> new MembersMenu(teamId).open(p)));

        if (leader) {
            set(12, Button.of(Icons.named(Items.NAME_TAG, Msg.menu("menu.ranks"), List.of(Msg.menu("menu.ranks_lore"))),
                    (p, c) -> new RanksMenu(teamId).open(p)));
        }
        if (Features.on(Features.ALLIES)) {
            set(14, Button.of(Icons.named(Items.SHIELD, Msg.menu("menu.allies"), List.of(Msg.menu("menu.allies_lore", "count", t.allies.size()))),
                    (p, c) -> new AlliesMenu(teamId).open(p)));
        }
        set(16, Button.of(Icons.named(Items.COMPARATOR, Msg.menu("menu.settings"), List.of(Msg.menu("menu.settings_lore"))),
                (p, c) -> new SettingsMenu(teamId).open(p)));

        if (Bank.available()) {
            set(19, Button.of(Icons.named(Items.GOLD_INGOT, Msg.menu("menu.bank"), List.of(Msg.menu("menu.bank_lore", "balance", Bank.format(Bank.balance(t))))),
                    (p, c) -> new BankMenu(teamId).open(p)));
        }
        if (TeamChest.on() && t.can(me, TeamPerm.USE_CHEST)) {
            set(21, Button.of(Icons.named(Items.CHEST, Msg.menu("menu.chest"), List.of(Msg.menu("menu.chest_lore"))),
                    (p, c) -> {
                        String err = TeamChest.open(p);
                        if (err != null) Msg.send(p, err);
                    }));
        }
        if (Features.on(Features.CHAT) && Features.on(Features.CHAT_TOGGLE) && TeamChat.channelOn(TeamChat.TEAM)) {
            String ch = TeamChat.channel(me);
            set(23, Button.of(Icons.named(Items.PAPER, Msg.menu("menu.chat"), List.of(Msg.menu("menu.chat_lore", "channel",
                            Msg.raw(ch.isEmpty() ? "chat.public" : "chat." + ch)))),
                    (p, c) -> {
                        TeamChat.toggle(p.getUUID(), TeamChat.TEAM);
                        String now = TeamChat.channel(p.getUUID());
                        Msg.send(p, now.isEmpty() ? "chat.toggle_public" : "chat.toggle_" + now);
                        refresh();
                    }));
        }
        set(25, Button.of(Icons.named(Items.OAK_DOOR, Msg.menu("menu.leave"), List.of(Msg.menu(leader ? "menu.leave_lore_leader" : "menu.leave_lore"))),
                (p, c) -> ConfirmMenu.ask(p, Icons.named(Items.OAK_DOOR, Msg.menu("menu.leave")), List.of(Msg.menu("menu.leave_confirm", "team", t.name)),
                        q -> {
                            String err = TeamService.leave(q.getUUID());
                            if (err != null) Msg.send(q, err);
                            else Msg.send(q, "team.you_left", "team", t.name);
                        }, TeamMenu::show)));
        if (TeamHomes.on() && (t.can(me, TeamPerm.USE_HOME) || t.can(me, TeamPerm.SET_HOME))) {
            set(29, Button.of(Icons.named(Items.RED_BED, Msg.menu(TeamHomes.warpsOn() ? "menu.home_warps" : "menu.home"),
                            List.of(Msg.menu("menu.home_lore", "warps", t.warps.size(), "max", TeamHomes.maxWarps(t)))),
                    (p, c) -> new WarpsMenu(teamId).open(p)));
        }
        if (Score.on() || Levels.on()) {
            List<Component> lore = new java.util.ArrayList<>();
            if (Levels.on()) lore.add(Msg.menu("menu.level_lore", "level", Levels.of(t), "max", Levels.max()));
            if (Score.on()) lore.add(Msg.menu("menu.score_lore", "score", t.score));
            if (Levels.on()) {
                long next = Levels.nextNeed(t);
                if (next >= 0) lore.add(Msg.menu("menu.level_next", "have", t.score, "need", next));
            }
            List<String> buffs = com.tac5studios.elementsteams.buffs.TeamBuffs.active(t);
            if (!buffs.isEmpty()) lore.add(Msg.menu("menu.level_buffs", "buffs", String.join(", ", buffs)));
            set(33, Button.display(Icons.named(Items.EXPERIENCE_BOTTLE, Msg.menu("menu.level"), lore)));
        }
        if (leader) {
            set(31, Button.of(Icons.named(Items.TNT, Msg.menu("menu.disband"), List.of(Msg.menu("menu.disband_lore"))),
                    (p, c) -> ConfirmMenu.ask(p, Icons.named(Items.TNT, Msg.menu("menu.disband")), List.of(Msg.menu("menu.disband_confirm", "team", t.name)),
                            q -> {
                                Team now = team();
                                if (now != null && q.getUUID().equals(now.leader())) TeamService.disband(now, q.getUUID(), "disbanded by the leader");
                            }, TeamMenu::show)));
        }
        for (int r = 0; r < rows(); r++) fillRow(r);
    }

    /** A player head with a name and lore. */
    static ItemStack head(UUID player, Component name, List<Component> lore) {
        ItemStack s = new ItemStack(Items.PLAYER_HEAD);
        s.set(DataComponents.PROFILE, new ResolvableProfile(new GameProfile(player, TeamService.nameOf(player))));
        return Icons.name(s, name, lore);
    }
}
