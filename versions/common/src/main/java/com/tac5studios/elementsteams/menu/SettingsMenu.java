package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.glow.TeamGlow;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import com.tac5studios.elementsteams.ui.TextInput;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;

/** Tag, color, team name, join mode and friendly fire. */
final class SettingsMenu extends Menu {

    private final UUID teamId;

    SettingsMenu(UUID teamId) {
        super(3, Msg.menu("menu.settings"));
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
        boolean leader = viewer.getUUID().equals(t.leader());
        boolean tagPerm = t.can(viewer.getUUID(), TeamPerm.SET_TAG);

        set(10, Button.of(Icons.named(Items.NAME_TAG, Msg.menu("menu.set_tag", "tag", t.coloredTag()),
                        tagPerm ? List.of(Msg.menu("menu.click_change")) : List.of()),
                (p, c) -> {
                    if (!tagPerm) return;
                    TextInput.ask(p, Msg.menu("menu.tag_prompt"), t.tag, (q, tag) -> {
                        Team now = team();
                        if (now == null) return;
                        String err = TeamService.setTag(now, tag.trim());
                        if (err != null) Msg.send(q, err);
                        else TeamService.tell(now, "team.tag_set", "tag", now.coloredTag());
                        open(q);
                    }, this::open);
                }));

        set(11, Button.of(Icons.named(Items.CYAN_DYE, Msg.menu("menu.set_color", "tag", t.coloredTag()),
                        tagPerm ? List.of(Msg.menu("menu.click_next_color")) : List.of()),
                (p, c) -> {
                    if (!tagPerm) return;
                    List<String> colors = Settings.colors();
                    int i = colors.indexOf(t.color);
                    TeamService.setColor(t, colors.get((i + 1) % colors.size()));
                    refresh();
                }));

        if (leader) {
            set(13, Button.of(Icons.named(Items.WHITE_BANNER, Msg.menu("menu.rename_team", "team", t.name), List.of(Msg.menu("menu.click_change"))),
                    (p, c) -> TextInput.ask(p, Msg.menu("menu.rename_prompt"), t.name, (q, name) -> {
                        Team now = team();
                        if (now == null) return;
                        String err = TeamService.rename(now, name);
                        if (err != null) Msg.send(q, err);
                        else TeamService.tell(now, "team.renamed", "team", now.name);
                        open(q);
                    }, this::open)));
            if (Features.on(Features.OPEN_JOIN)) {
                set(15, Button.of(Icons.named(t.open ? Items.LIME_DYE : Items.GRAY_DYE,
                                Msg.menu("menu.join_mode", "mode", Msg.raw(t.open ? "team.open" : "team.invite_only")), List.of(Msg.menu("menu.click_toggle"))),
                        (p, c) -> {
                            t.open = !t.open;
                            TeamStore.markDirty();
                            TeamService.tell(t, t.open ? "team.now_open" : "team.now_invite_only");
                            refresh();
                        }));
            }
            if (Features.on(Features.FRIENDLY_FIRE)) {
                set(16, Button.of(Icons.named(t.friendlyFire ? Items.IRON_SWORD : Items.WOODEN_SWORD,
                                Msg.menu(t.friendlyFire ? "menu.ff_on" : "menu.ff_off"), List.of(Msg.menu("menu.click_toggle"))),
                        (p, c) -> {
                            t.friendlyFire = !t.friendlyFire;
                            TeamStore.markDirty();
                            TeamService.tell(t, t.friendlyFire ? "team.ff_on" : "team.ff_off");
                            refresh();
                        }));
            }
        }
        if (TeamGlow.on()) {
            boolean glow = TeamGlow.isOn(viewer.getUUID());
            set(21, Button.of(Icons.named(glow ? Items.GLOWSTONE_DUST : Items.GUNPOWDER, Msg.menu(glow ? "menu.glow_on" : "menu.glow_off"),
                            List.of(Msg.menu("menu.glow_lore"), Msg.menu("menu.click_toggle"))),
                    (p, c) -> {
                        Msg.send(p, TeamGlow.toggle(p.getUUID()) ? "glow.on" : "glow.off");
                        refresh();
                    }));
        }
        if (Features.on(Features.MOTD) && t.can(viewer.getUUID(), TeamPerm.SET_MOTD)) {
            set(23, Button.of(Icons.named(Items.OAK_SIGN, Msg.menu("menu.motd"), List.of(
                            Msg.menu(t.motd.isEmpty() ? "menu.motd_empty" : "menu.motd_text", "text", t.motd), Msg.menu("menu.click_change"), Msg.menu("menu.right_remove"))),
                    (p, c) -> {
                        if (c.isRight()) {
                            String err = TeamService.setMotd(p.getUUID(), "");
                            if (err != null) Msg.send(p, err);
                            refresh();
                            return;
                        }
                        TextInput.ask(p, Msg.menu("menu.motd_prompt"), t.motd, (q, text) -> {
                            String err = TeamService.setMotd(q.getUUID(), text);
                            if (err != null) Msg.send(q, err);
                            open(q);
                        }, this::open);
                    }));
        }
        set(18, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> TeamMenu.show(p)));
        for (int row = 0; row < rows(); row++) fillRow(row);
    }
}
