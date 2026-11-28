package com.tac5studios.elementsteams.config;

import com.tac5studios.elementsteams.ElementsTeams;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Overlap guard: with another team mod installed, players would end up in two team systems at once.
 * Teams then stays inactive (no team commands, other mods see no teams) unless force_on is set.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class OverlapGuard {

    private static final Map<String, String> TEAM_MODS = new LinkedHashMap<>();
    static {
        TEAM_MODS.put("ftbteams", "FTB Teams");
        TEAM_MODS.put("openpartiesandclaims", "Open Parties and Claims");
        TEAM_MODS.put("argonauts", "Argonauts");
    }

    private static List<String> found;

    private OverlapGuard() {}

    public static List<String> found() {
        if (found == null) {
            List<String> out = new ArrayList<>();
            try {
                for (String id : TEAM_MODS.keySet()) if (ModList.get().isLoaded(id)) out.add(id);
                for (String id : Features.overlapMods()) if (!id.isBlank() && ModList.get().isLoaded(id) && !out.contains(id)) out.add(id);
            } catch (RuntimeException e) {
                return List.of();
            }
            found = out;
        }
        return found;
    }

    public static boolean active() {
        return !forceOn() && !found().isEmpty();
    }

    private static boolean forceOn() {
        if (Features.OVERLAP_FORCE == null) return false;
        try {
            return Features.OVERLAP_FORCE.getAsBoolean();
        } catch (IllegalStateException notLoaded) {
            return Features.OVERLAP_FORCE.getDefault();
        }
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        found = null; // read features.toml's extra list now that it's loaded
        if (!active()) return;
        List<String> names = new ArrayList<>();
        for (String id : found()) names.add(TEAM_MODS.getOrDefault(id, id));
        ElementsTeams.LOGGER.warn("[Teams] {} is installed, so Elements: Teams is inactive. Remove it and restart,"
                + " or set force_on = true under [overlap_guard] in features.toml.", String.join(", ", names));
    }
}
