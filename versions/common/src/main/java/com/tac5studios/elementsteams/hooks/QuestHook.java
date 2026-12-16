package com.tac5studios.elementsteams.hooks;

import com.tac5studios.elementsteams.util.Players;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/**
 * Team quests through Odyssey Quests (mod id heracles). Teams registers itself as a Heracles team provider,
 * so members share quest progress: a task done by one member counts for the whole team, and a player who
 * joins a team gets the team's progress. Quests the pack maker set to individual progress stay per player.
 * Everything is reached by reflection; nothing loads when the mod isn't installed.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class QuestHook {

    private static final String PROVIDER = "earth.terrarium.heracles.api.teams.TeamProvider";
    private static final String PROVIDERS = "earth.terrarium.heracles.api.teams.TeamProviders";

    private static boolean registered;
    /** Heracles' "this player changed teams" callback. */
    private static volatile BiConsumer<ServerLevel, UUID> changer;

    private QuestHook() {}

    public static boolean on() {
        return registered && Features.on(Features.TEAMS, Features.QUESTS);
    }

    /** Before Heracles reads its providers (it does so while the server starts). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAboutToStart(ServerAboutToStartEvent e) {
        if (registered || !ModList.get().isLoaded("heracles") || !Features.on(Features.TEAMS, Features.QUESTS)) return;
        try {
            Class<?> providerType = Class.forName(PROVIDER);
            Object provider = Proxy.newProxyInstance(providerType.getClassLoader(), new Class<?>[] {providerType}, (proxy, m, args) -> switch (m.getName()) {
                case "getTeams" -> teams(args[args.length - 1] instanceof UUID u ? u : ((ServerPlayer) args[0]).getUUID());
                case "setupTeamChanger" -> {
                    @SuppressWarnings("unchecked") BiConsumer<ServerLevel, UUID> c = (BiConsumer<ServerLevel, UUID>) args[0];
                    changer = c;
                    yield null;
                }
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "Elements: Teams";
                default -> null;
            });
            Method register = Class.forName(PROVIDERS).getMethod("register", ResourceLocation.class, providerType);
            register.invoke(null, ResourceLocation.fromNamespaceAndPath(ElementsTeams.MOD_ID, "teams"), provider);
            registered = true;
            ElementsTeams.LOGGER.info("[Teams] Hooked into Odyssey Quests: team members share quest progress.");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            ElementsTeams.LOGGER.warn("[Teams] Couldn't hook into Odyssey Quests: {}", ex.toString());
        }
    }

    /** The player's teammates (not the player), as Heracles wants them: one list per team. */
    private static Stream<List<UUID>> teams(UUID player) {
        if (!on()) return Stream.empty();
        Team t = TeamStore.of(player);
        if (t == null) return Stream.empty();
        List<UUID> others = new ArrayList<>(t.members.keySet());
        others.remove(player);
        return others.isEmpty() ? Stream.empty() : Stream.of(others);
    }

    /** Tells Heracles a player joined a team, so they get the team's quest progress. */
    public static void joined(ServerPlayer p) {
        BiConsumer<ServerLevel, UUID> c = changer;
        if (!on() || c == null) return;
        try {
            c.accept(Players.level(p), p.getUUID());
        } catch (RuntimeException ex) {
            ElementsTeams.LOGGER.warn("[Teams] Odyssey Quests team sync failed: {}", ex.toString());
        }
    }
}
