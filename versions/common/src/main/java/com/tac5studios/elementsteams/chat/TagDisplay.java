package com.tac5studios.elementsteams.chat;

import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import com.tac5studios.elementsteams.util.Text;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.UUID;

/**
 * Without Elements: Nexus: the team tag goes in front of the player's name in chat ([display] chat_tag).
 * With Nexus installed this does nothing; Nexus shows {team} in its own chat format, tab list and nametags.
 * Never uses vanilla scoreboard teams.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class TagDisplay {

    private static Boolean nexus;

    private TagDisplay() {}

    private static boolean on() {
        if (nexus == null) nexus = ModList.get().isLoaded("elements_nexus");
        return !nexus && Features.on(Features.TEAMS, Features.DISPLAY_CHAT_TAG);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onNameFormat(PlayerEvent.NameFormat e) {
        if (!on()) return;
        Team t = TeamStore.of(e.getEntity().getUUID());
        if (t == null) return;
        String tag = Settings.chatTag().replace("{tag}", t.coloredTag());
        e.setDisplayname(Component.empty().append(Text.color(tag)).append(e.getDisplayname()));
    }

    /** Re-reads a player's chat name after their team changed. */
    public static void refresh(UUID player) {
        ServerPlayer p = TeamService.online(player);
        if (p != null) p.refreshDisplayName();
    }
}
