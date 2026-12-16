package com.tac5studios.elementsteams.team;

import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.messages.Msg;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** On join: the team's message of the day, and open join requests for members who can invite. */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class LoginNotices {

    private LoginNotices() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !Features.on(Features.TEAMS)) return;
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return;
        TeamService.showMotd(p, t);
        if (TeamService.requestsOn() && t.can(p.getUUID(), TeamPerm.INVITE)) {
            int n = TeamService.requests(t).size();
            if (n > 0) p.sendSystemMessage(Msg.text("request.waiting", "count", n).append(" ")
                    .append(Msg.button("request.view_button", "request.view_hover", "/team requests")));
        }
    }
}
