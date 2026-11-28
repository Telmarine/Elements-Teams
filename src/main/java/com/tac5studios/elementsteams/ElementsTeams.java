package com.tac5studios.elementsteams;

import com.tac5studios.elementsteams.config.Features;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Elements: Teams. Dedicated servers only; players install nothing.
 *
 * <p>Everything starts from server events (each class subscribes itself):
 *   config.Settings / messages.Msg   settings.toml, messages.toml
 *   perms.Perm                       permission nodes
 *   team.TeamStore                   team data in the world folder
 *   commands.*                       /team, /tc, /ac, /teams
 *   chat.TeamChat                    team and ally chat, chat tag
 *   protect.FriendlyFire             no damage between teammates (and allies, pets)
 *   bank.Bank                        team bank through Elements: Vault
 *   api.TeamsAPI                     what other mods read
 */
@Mod(value = ElementsTeams.MOD_ID, dist = Dist.DEDICATED_SERVER)
public class ElementsTeams {

    public static final String MOD_ID = "elements_teams";
    public static final Logger LOGGER = LoggerFactory.getLogger("ElementsTeams");

    public ElementsTeams(ModContainer container) {
        Features.register(container);
        LOGGER.info("[Teams] Elements: Teams loading.");
    }
}
