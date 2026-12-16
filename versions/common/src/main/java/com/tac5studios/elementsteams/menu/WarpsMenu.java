package com.tac5studios.elementsteams.menu;

import com.tac5studios.elementsteams.home.TeamHomes;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.team.Spot;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.ui.Button;
import com.tac5studios.elementsteams.ui.ConfirmMenu;
import com.tac5studios.elementsteams.ui.Icons;
import com.tac5studios.elementsteams.ui.Menu;
import com.tac5studios.elementsteams.ui.TextInput;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Team home (top) and warps. Click to go; with Set Team Home, set here or remove. */
final class WarpsMenu extends Menu {

    private final UUID teamId;

    WarpsMenu(UUID teamId) {
        super(4, Msg.menu("menu.home_title"));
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
        boolean manage = t.can(viewer.getUUID(), TeamPerm.SET_HOME);
        boolean use = t.can(viewer.getUUID(), TeamPerm.USE_HOME);

        List<net.minecraft.network.chat.Component> lore = new ArrayList<>();
        if (t.home == null) lore.add(Msg.menu("menu.home_none"));
        else {
            lore.add(Msg.menu("menu.spot_where", "coords", t.home.coords(), "dim", t.home.dim));
            if (use) lore.add(Msg.menu("menu.click_go"));
        }
        if (manage) lore.add(Msg.menu("menu.shift_set_here"));
        set(4, Button.of(Icons.named(Items.RED_BED, Msg.menu("menu.home"), lore), (p, c) -> {
            if (c.isShift()) {
                if (!manage) return;
                String err = TeamHomes.setHome(p);
                if (err != null) Msg.send(p, err);
                refresh();
                return;
            }
            if (!use || t.home == null) return;
            p.closeContainer();
            String err = TeamHomes.home(p);
            if (err != null && !err.isEmpty()) Msg.send(p, err);
        }));

        if (TeamHomes.warpsOn()) {
            int slot = 9;
            for (Map.Entry<String, Spot> e : t.warps.entrySet()) {
                if (slot > 26) break;
                String name = e.getKey();
                List<net.minecraft.network.chat.Component> wl = new ArrayList<>();
                wl.add(Msg.menu("menu.spot_where", "coords", e.getValue().coords(), "dim", e.getValue().dim));
                if (use) wl.add(Msg.menu("menu.click_go"));
                if (manage) wl.add(Msg.menu("menu.right_remove"));
                set(slot++, Button.of(Icons.named(Items.ENDER_PEARL, Msg.menu("menu.warp_name", "warp", name), wl), (p, c) -> {
                    if (c.isRight()) {
                        if (!manage) return;
                        ConfirmMenu.ask(p, Icons.named(Items.ENDER_PEARL, Msg.menu("menu.warp_name", "warp", name)),
                                List.of(Msg.menu("menu.warp_remove_confirm", "warp", name)), q -> {
                                    String err = TeamHomes.delWarp(q, name);
                                    if (err != null) Msg.send(q, err);
                                    open(q);
                                }, this::open);
                        return;
                    }
                    if (!use) return;
                    p.closeContainer();
                    String err = TeamHomes.warp(p, name);
                    if (err != null && !err.isEmpty()) Msg.send(p, err);
                }));
            }
            if (manage) {
                set(31, Button.of(Icons.named(Items.LIME_DYE, Msg.menu("menu.warp_add"),
                                List.of(Msg.menu("menu.warp_add_lore", "count", t.warps.size(), "max", TeamHomes.maxWarps(t)))),
                        (p, c) -> TextInput.ask(p, Msg.menu("menu.warp_prompt"), "", (q, name) -> {
                            String err = TeamHomes.setWarp(q, name.trim());
                            if (err != null) Msg.send(q, err);
                            open(q);
                        }, this::open)));
            }
        }
        set(27, Button.of(Icons.named(Items.ARROW, Msg.menu("menu.back")), (p, c) -> TeamMenu.show(p)));
        for (int row = 0; row < rows(); row++) fillRow(row);
    }
}
