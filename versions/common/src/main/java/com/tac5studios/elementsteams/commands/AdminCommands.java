package com.tac5studios.elementsteams.commands;

import com.tac5studios.elementsteams.compat.V;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.perms.Perm;
import com.tac5studios.elementsteams.progress.Score;
import com.tac5studios.elementsteams.transfer.Importer;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.UUID;

/** /teams reload and /teams admin. Console can run all of them. */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class AdminCommands {

    private AdminCommands() {}

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent e) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("teams")
                .requires(s -> Perm.has(s, Perm.ADMIN) || Perm.has(s, Perm.RELOAD));

        if (Features.on(Features.ADMIN_RELOAD)) {
            root.then(Commands.literal("reload").requires(s -> Perm.has(s, Perm.RELOAD)).executes(c -> {
                Settings.load();
                Msg.load();
                Msg.sendLogged(c.getSource(), "admin.reloaded");
                return 1;
            }));
        }

        if (Features.on(Features.ADMIN) && Features.on(Features.TEAMS)) {
            root.then(Commands.literal("admin").requires(s -> Perm.has(s, Perm.ADMIN))
                    .then(Commands.literal("disband").then(Commands.argument("team", StringArgumentType.word()).suggests(TeamCommands.TEAMS)
                            .executes(c -> {
                                Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                                if (t == null) return TeamCommands.fail(c, "error.no_such_team");
                                String name = t.name;
                                TeamService.disband(t, null, "disbanded by staff");
                                Msg.sendLogged(c.getSource(), "admin.disbanded", "team", name);
                                return 1;
                            })))
                    .then(Commands.literal("rename").then(Commands.argument("team", StringArgumentType.word()).suggests(TeamCommands.TEAMS)
                            .then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                                Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                                if (t == null) return TeamCommands.fail(c, "error.no_such_team");
                                String err = TeamService.rename(t, StringArgumentType.getString(c, "name"));
                                if (err != null) return TeamCommands.fail(c, err);
                                Msg.sendLogged(c.getSource(), "admin.renamed", "team", t.name);
                                return 1;
                            }))))
                    .then(Commands.literal("setleader").then(Commands.argument("team", StringArgumentType.word()).suggests(TeamCommands.TEAMS)
                            .then(Commands.argument("player", StringArgumentType.word()).executes(c -> {
                                Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                                if (t == null) return TeamCommands.fail(c, "error.no_such_team");
                                UUID id = TeamService.idOf(StringArgumentType.getString(c, "player"));
                                if (id == null || !t.members.containsKey(id)) return TeamCommands.fail(c, "error.not_member");
                                TeamService.forceLeader(t, id);
                                Msg.sendLogged(c.getSource(), "admin.leader_set", "team", t.name, "player", TeamService.nameOf(id));
                                return 1;
                            }))))
                    .then(Commands.literal("info").then(Commands.argument("team", StringArgumentType.word()).suggests(TeamCommands.TEAMS)
                            .executes(c -> {
                                Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                                if (t == null) return TeamCommands.fail(c, "error.no_such_team");
                                TeamCommands.info(c.getSource(), t);
                                return 1;
                            })))
                    .then(score()));
        }

        if (Features.on(Features.IMPORT) && Features.on(Features.TEAMS)) {
            root.then(Commands.literal("import").requires(s -> Perm.has(s, Perm.ADMIN))
                    .then(Commands.argument("mod", StringArgumentType.word())
                            .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Importer.SOURCES, b))
                            .executes(c -> Importer.run(c.getSource(), StringArgumentType.getString(c, "mod"), false))
                            .then(Commands.literal("confirm")
                                    .executes(c -> Importer.run(c.getSource(), StringArgumentType.getString(c, "mod"), true)))));
        }

        // Vanilla /team, moved here so Teams can use /team (OP 2, same as before)
        if (TeamCommands.vanillaTeam != null) {
            root.then(Commands.literal("scoreboard").requires(s -> V.C.hasOp(s, 2)).redirect(TeamCommands.vanillaTeam));
        }

        e.getDispatcher().register(root);
    }

    /** /teams admin score <team> add|remove|set <amount> (only while score is on). */
    private static LiteralArgumentBuilder<CommandSourceStack> score() {
        var team = Commands.argument("team", StringArgumentType.word()).suggests(TeamCommands.TEAMS);
        for (String op : new String[] {"add", "remove", "set"}) {
            team.then(Commands.literal(op).then(Commands.argument("amount", LongArgumentType.longArg(0)).executes(c -> {
                        Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                        if (t == null) return TeamCommands.fail(c, "error.no_such_team");
                        long amount = LongArgumentType.getLong(c, "amount");
                        switch (op) {
                            case "add" -> Score.add(t, amount);
                            case "remove" -> Score.add(t, -amount);
                            default -> Score.set(t, amount);
                        }
                        Msg.sendLogged(c.getSource(), "admin.score_set", "team", t.name, "score", t.score);
                        return 1;
                    })));
        }
        return Commands.literal("score").requires(x -> Score.on()).then(team);
    }
}
