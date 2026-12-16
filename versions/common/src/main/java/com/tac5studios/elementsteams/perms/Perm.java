package com.tac5studios.elementsteams.perms;

import com.tac5studios.elementsteams.compat.V;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every Elements: Teams permission node. Nodes go through the NeoForge PermissionAPI, so they work with
 * Elements: Nexus ranks, any other permission mod, or plain OP levels. All nodes are registered at startup.
 */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class Perm {

    private static final Map<String, PermissionNode<Boolean>> NODES = new LinkedHashMap<>();
    private static final Map<String, Integer> OP = new LinkedHashMap<>();

    /** /team, invite, join, leave, kick, ally, transfer, bank. */
    public static final String USE = node("use", 0);
    /** /team create. */
    public static final String CREATE = node("create", 0);
    /** /tc and /ac. */
    public static final String CHAT = node("chat", 0);
    /** /team home, sethome and warps (team rank permissions decide the rest). */
    public static final String HOME = node("home", 0);
    /** /team top. */
    public static final String TOP = node("top", 0);
    /** /teams admin. */
    public static final String ADMIN = node("admin", 2);
    /** /teams reload. */
    public static final String RELOAD = node("reload", 2);

    /** Team size for teams this player leads. -1 (unset) = max_members in settings.toml. Nexus: "teams.size=15". */
    public static final PermissionNode<Integer> SIZE = new PermissionNode<>("teams", "size", PermissionTypes.INTEGER,
            (player, uuid, ctx) -> -1);

    private Perm() {}

    private static String node(String path, int opLevel) {
        PermissionNode<Boolean> n = new PermissionNode<>("teams", path, PermissionTypes.BOOLEAN,
                (player, uuid, ctx) -> player != null && V.C.hasOp(player, opLevel));
        n.setInformation(Component.literal("teams." + path), Component.literal("Default: " + (opLevel == 0 ? "everyone" : "OP level 2+")));
        NODES.put(n.getNodeName(), n);
        OP.put(n.getNodeName(), opLevel);
        return n.getNodeName();
    }

    @SubscribeEvent
    public static void onGatherNodes(PermissionGatherEvent.Nodes event) {
        List<PermissionNode<?>> all = new ArrayList<>(NODES.values());
        all.add(SIZE);
        event.addNodes(all.toArray(new PermissionNode<?>[0]));
        ElementsTeams.LOGGER.info("[Teams] {} permission nodes registered.", all.size());
    }

    public static boolean has(CommandSourceStack source, String node) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return V.C.hasOp(source, 2);
        return has(player, node);
    }

    public static boolean has(ServerPlayer player, String node) {
        PermissionNode<Boolean> n = NODES.get(node);
        if (n == null) return false;
        try {
            return PermissionAPI.getPermission(player, n);
        } catch (RuntimeException ex) {
            return V.C.hasOp(player, OP.get(node));
        }
    }

    /** The teams.size value for a player who may be offline, or -1 when nothing sets it. */
    public static int size(UUID player) {
        try {
            return PermissionAPI.getOfflinePermission(player, SIZE);
        } catch (RuntimeException ex) {
            return -1;
        }
    }

    /** Commands only appear while teams are on. */
    public static boolean teamsOn() {
        return Features.on(Features.TEAMS);
    }
}
