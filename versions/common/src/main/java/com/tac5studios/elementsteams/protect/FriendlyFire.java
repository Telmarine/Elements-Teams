package com.tac5studios.elementsteams.protect;

import com.tac5studios.elementsteams.compat.V;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.UUID;

/**
 * No damage between members of the same team (unless the team turned friendly fire on),
 * between allied teams, and to teammates' tamed animals. Arrows and other projectiles count as their shooter.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class FriendlyFire {

    private FriendlyFire() {}

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent e) {
        if (!Features.on(Features.TEAMS, Features.FRIENDLY_FIRE)) return;
        Entity src = e.getSource().getEntity();
        if (!(src instanceof ServerPlayer attacker)) return;
        UUID victim;
        if (e.getEntity() instanceof ServerPlayer p) {
            if (p == attacker) return;
            victim = p.getUUID();
        } else if (Features.on(Features.FF_PETS) && e.getEntity() instanceof OwnableEntity pet && V.C.ownerId(pet) != null) {
            victim = V.C.ownerId(pet);
            if (attacker.getUUID().equals(victim)) return;
        } else {
            return;
        }
        Team a = TeamStore.of(attacker.getUUID());
        if (a == null) return;
        Team v = TeamStore.of(victim);
        if (v == null) return;
        boolean blocked = a == v ? !a.friendlyFire : Features.on(Features.ALLIES, Features.FF_ALLIES) && a.allies.contains(v.id);
        if (blocked) e.setCanceled(true);
    }
}
