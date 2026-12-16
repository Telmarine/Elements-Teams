package com.tac5studios.elementsteams.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.bank.Bank;
import com.tac5studios.elementsteams.buffs.TeamBuffs;
import com.tac5studios.elementsteams.chest.TeamChest;
import com.tac5studios.elementsteams.glow.TeamGlow;
import com.tac5studios.elementsteams.ping.TeamPing;
import com.tac5studios.elementsteams.progress.Leaderboard;
import com.tac5studios.elementsteams.chat.TeamChat;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.home.TeamHomes;
import com.tac5studios.elementsteams.menu.TeamMenu;
import com.tac5studios.elementsteams.progress.Levels;
import com.tac5studios.elementsteams.progress.Score;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.perms.Perm;
import com.tac5studios.elementsteams.team.Team;
import com.tac5studios.elementsteams.team.TeamPerm;
import com.tac5studios.elementsteams.team.TeamRank;
import com.tac5studios.elementsteams.team.TeamService;
import com.tac5studios.elementsteams.team.TeamStore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** /team, /tc and /ac. */
@EventBusSubscriber(modid = ElementsTeams.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class TeamCommands {

    private TeamCommands() {}

    static final SuggestionProvider<CommandSourceStack> TEAMS =
            (c, b) -> SharedSuggestionProvider.suggest(TeamStore.all().stream().map(t -> t.name), b);

    static final SuggestionProvider<CommandSourceStack> MEMBERS = (c, b) -> {
        ServerPlayer p = c.getSource().getPlayer();
        Team t = p == null ? null : TeamStore.of(p.getUUID());
        List<String> names = new ArrayList<>();
        if (t != null) for (UUID m : t.members.keySet()) if (!m.equals(p.getUUID())) names.add(TeamService.nameOf(m));
        return SharedSuggestionProvider.suggest(names, b);
    };

    /** Vanilla's /team, moved to /teams scoreboard by {@link #takeOverTeam}. */
    static CommandNode<CommandSourceStack> vanillaTeam;

    /** Runs before {@link AdminCommands}, which adds /teams scoreboard. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRegister(RegisterCommandsEvent e) {
        vanillaTeam = null;
        if (!Features.on(Features.TEAMS)) return;
        takeOverTeam(e.getDispatcher().getRoot());
        register(e.getDispatcher());
        if (Features.on(Features.CHAT)) {
            chat(e.getDispatcher(), "tc", TeamChat.TEAM);
            chat(e.getDispatcher(), "ac", TeamChat.ALLY);
        }
    }

    /**
     * Vanilla /team needs OP 2, and a second /team registered on top of it keeps that requirement,
     * so players couldn't use Teams' /team at all. Vanilla's node is taken out here and kept for
     * /teams scoreboard (OP 2).
     */
    private static void takeOverTeam(RootCommandNode<CommandSourceStack> root) {
        CommandNode<CommandSourceStack> node = root.getChild("team");
        if (node == null) return;
        try {
            for (String name : new String[] {"children", "literals"}) {
                Field f = CommandNode.class.getDeclaredField(name);
                f.setAccessible(true);
                ((Map<?, ?>) f.get(root)).remove("team");
            }
            vanillaTeam = node;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            ElementsTeams.LOGGER.error("[Teams] Couldn't replace vanilla /team, only OPs can use /team", ex);
        }
    }

    private static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("team")
                .requires(s -> Perm.has(s, Perm.USE))
                .executes(TeamCommands::menu);

        root.then(Commands.literal("create").requires(s -> Perm.has(s, Perm.CREATE))
                .then(Commands.argument("name", StringArgumentType.word())
                        .executes(c -> create(c, StringArgumentType.getString(c, "name"), null))
                        .then(Commands.argument("tag", StringArgumentType.word())
                                .executes(c -> create(c, StringArgumentType.getString(c, "name"), StringArgumentType.getString(c, "tag"))))));

        root.then(Commands.literal("invite").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            ServerPlayer to = EntityArgument.getPlayer(c, "player");
            String err = TeamService.invite(p, to);
            if (err != null) return fail(c, err);
            Team t = TeamStore.of(p.getUUID());
            if (t == null) return fail(c, "error.not_in_team");
            Msg.send(p, "team.invite_sent", "player", to.getGameProfile().getName());
            to.sendSystemMessage(Msg.text("team.invite_received", "team", t.name, "player", p.getGameProfile().getName())
                    .append(" ").append(Msg.button("team.invite_accept", "team.invite_accept_hover", "/team join " + t.name, "team", t.name)));
            return 1;
        })));

        root.then(Commands.literal("join").then(Commands.argument("team", StringArgumentType.word()).suggests(TEAMS).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
            if (t == null) return fail(c, "error.no_such_team");
            String err = TeamService.join(p, t);
            return err != null ? fail(c, err) : 1;
        })));

        root.then(Commands.literal("leave").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Team t = TeamStore.of(p.getUUID());
            if (t == null) return fail(c, "error.not_in_team");
            String err = TeamService.leave(p.getUUID());
            if (err != null) return fail(c, err);
            Msg.send(p, "team.you_left", "team", t.name);
            return 1;
        }));

        root.then(Commands.literal("kick").then(Commands.argument("player", StringArgumentType.word()).suggests(MEMBERS).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            UUID target = member(p, StringArgumentType.getString(c, "player"));
            if (target == null) return fail(c, "error.not_member");
            String err = TeamService.kick(p.getUUID(), target);
            return err != null ? fail(c, err) : 1;
        })));

        root.then(Commands.literal("promote").then(Commands.argument("player", StringArgumentType.word()).suggests(MEMBERS)
                .executes(c -> promote(c, true))));
        root.then(Commands.literal("demote").then(Commands.argument("player", StringArgumentType.word()).suggests(MEMBERS)
                .executes(c -> promote(c, false))));

        root.then(Commands.literal("transfer").then(Commands.argument("player", StringArgumentType.word()).suggests(MEMBERS).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            UUID target = member(p, StringArgumentType.getString(c, "player"));
            if (target == null) return fail(c, "error.not_member");
            String err = TeamService.transfer(p.getUUID(), target);
            return err != null ? fail(c, err) : 1;
        })));

        root.then(Commands.literal("disband")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Team t = TeamStore.of(p.getUUID());
                    if (t == null) return fail(c, "error.not_in_team");
                    if (!p.getUUID().equals(t.leader())) return fail(c, "error.leader_only");
                    p.sendSystemMessage(Msg.text("team.disband_confirm", "team", t.name).append(" ")
                            .append(Msg.button("team.disband_button", "team.disband_hover", "/team disband confirm")));
                    return 1;
                })
                .then(Commands.literal("confirm").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Team t = TeamStore.of(p.getUUID());
                    if (t == null) return fail(c, "error.not_in_team");
                    if (!p.getUUID().equals(t.leader())) return fail(c, "error.leader_only");
                    TeamService.disband(t, p.getUUID(), "disbanded by the leader");
                    return 1;
                })));

        root.then(Commands.literal("ally").then(Commands.argument("team", StringArgumentType.word()).suggests(TEAMS).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            String err = TeamService.ally(p.getUUID(), TeamStore.byName(StringArgumentType.getString(c, "team")));
            return err != null ? fail(c, err) : 1;
        })));
        root.then(Commands.literal("unally").then(Commands.argument("team", StringArgumentType.word()).suggests(TEAMS).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            String err = TeamService.unally(p.getUUID(), TeamStore.byName(StringArgumentType.getString(c, "team")));
            return err != null ? fail(c, err) : 1;
        })));

        root.then(Commands.literal("info")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Team t = TeamStore.of(p.getUUID());
                    if (t == null) return fail(c, "error.not_in_team");
                    info(c.getSource(), t);
                    return 1;
                })
                .then(Commands.argument("team", StringArgumentType.word()).suggests(TEAMS).executes(c -> {
                    Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                    if (t == null) return fail(c, "error.no_such_team");
                    info(c.getSource(), t);
                    return 1;
                })));

        root.then(Commands.literal("list").executes(c -> {
            Msg.send(c.getSource(), "team.list_header", "count", TeamStore.all().size());
            for (Team t : TeamStore.all()) {
                Msg.send(c.getSource(), "team.list_line", "tag", t.coloredTag(), "team", t.name, "members", t.members.size(),
                        "open", Msg.raw(t.open ? "team.open" : "team.invite_only"));
            }
            return 1;
        }));

        root.then(Commands.literal("tag").then(Commands.argument("tag", StringArgumentType.word()).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Team t = TeamStore.of(p.getUUID());
            if (t == null) return fail(c, "error.not_in_team");
            if (!t.can(p.getUUID(), TeamPerm.SET_TAG)) return fail(c, "error.no_rank_permission");
            String err = TeamService.setTag(t, StringArgumentType.getString(c, "tag"));
            if (err != null) return fail(c, err);
            TeamService.tell(t, "team.tag_set", "tag", t.coloredTag());
            return 1;
        })));

        root.then(Commands.literal("color").then(Commands.argument("color", StringArgumentType.greedyString())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Settings.colors(), b)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Team t = TeamStore.of(p.getUUID());
                    if (t == null) return fail(c, "error.not_in_team");
                    if (!t.can(p.getUUID(), TeamPerm.SET_TAG)) return fail(c, "error.no_rank_permission");
                    String col = StringArgumentType.getString(c, "color");
                    if (!col.matches("&[0-9a-fA-F]|&#[0-9a-fA-F]{6}")) return fail(c, "error.color");
                    TeamService.setColor(t, col);
                    TeamService.tell(t, "team.tag_set", "tag", t.coloredTag());
                    return 1;
                })));

        root.then(Commands.literal("rename").then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Team t = TeamStore.of(p.getUUID());
            if (t == null) return fail(c, "error.not_in_team");
            if (!p.getUUID().equals(t.leader())) return fail(c, "error.leader_only");
            String err = TeamService.rename(t, StringArgumentType.getString(c, "name"));
            if (err != null) return fail(c, err);
            TeamService.tell(t, "team.renamed", "team", t.name);
            return 1;
        })));

        root.then(Commands.literal("joinmode")
                .then(Commands.literal("open").executes(c -> joinMode(c, true)))
                .then(Commands.literal("invite").executes(c -> joinMode(c, false))));

        root.then(Commands.literal("friendlyfire")
                .then(Commands.literal("on").executes(c -> friendlyFire(c, true)))
                .then(Commands.literal("off").executes(c -> friendlyFire(c, false))));

        root.then(Commands.literal("bank")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Team t = TeamStore.of(p.getUUID());
                    if (t == null) return fail(c, "error.not_in_team");
                    if (!Bank.available()) return fail(c, "bank.unavailable");
                    Msg.send(p, "bank.balance", "team", t.name, "balance", Bank.format(Bank.balance(t)));
                    return 1;
                })
                .then(Commands.literal("deposit").then(Commands.argument("amount", StringArgumentType.word()).executes(c -> {
                    String err = Bank.deposit(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "amount"));
                    return err != null ? fail(c, err) : 1;
                })))
                .then(Commands.literal("withdraw").then(Commands.argument("amount", StringArgumentType.word()).executes(c -> {
                    String err = Bank.withdraw(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "amount"));
                    return err != null ? fail(c, err) : 1;
                }))));

        if (TeamHomes.on()) {
            root.then(Commands.literal("home").requires(s -> Perm.has(s, Perm.HOME))
                    .executes(c -> done(c, TeamHomes.home(c.getSource().getPlayerOrException()))));
            root.then(Commands.literal("sethome").requires(s -> Perm.has(s, Perm.HOME))
                    .executes(c -> done(c, TeamHomes.setHome(c.getSource().getPlayerOrException()))));
            root.then(Commands.literal("delhome").requires(s -> Perm.has(s, Perm.HOME))
                    .executes(c -> done(c, TeamHomes.delHome(c.getSource().getPlayerOrException()))));
            if (Features.on(Features.WARPS)) {
                SuggestionProvider<CommandSourceStack> warps = (c, b) -> {
                    ServerPlayer p = c.getSource().getPlayer();
                    return SharedSuggestionProvider.suggest(p == null ? List.of() : TeamHomes.warpNames(p.getUUID()), b);
                };
                root.then(Commands.literal("warp").requires(s -> Perm.has(s, Perm.HOME))
                        .then(Commands.argument("warp", StringArgumentType.word()).suggests(warps)
                                .executes(c -> done(c, TeamHomes.warp(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "warp"))))));
                root.then(Commands.literal("setwarp").requires(s -> Perm.has(s, Perm.HOME))
                        .then(Commands.argument("warp", StringArgumentType.word()).suggests(warps)
                                .executes(c -> done(c, TeamHomes.setWarp(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "warp"))))));
                root.then(Commands.literal("delwarp").requires(s -> Perm.has(s, Perm.HOME))
                        .then(Commands.argument("warp", StringArgumentType.word()).suggests(warps)
                                .executes(c -> done(c, TeamHomes.delWarp(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "warp"))))));
                root.then(Commands.literal("warps").requires(s -> Perm.has(s, Perm.HOME)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Team t = TeamStore.of(p.getUUID());
                    if (t == null) return fail(c, "error.not_in_team");
                    Msg.send(p, "home.warps_header", "count", t.warps.size(), "max", TeamHomes.maxWarps(t));
                    for (var en : t.warps.entrySet()) Msg.send(p, "home.warps_line", "warp", en.getKey(), "coords", en.getValue().coords(), "dim", en.getValue().dim);
                    return 1;
                }));
            }
        }

        if (TeamChest.on()) {
            root.then(Commands.literal("chest").executes(c -> done(c, TeamChest.open(c.getSource().getPlayerOrException()))));
        }
        if (TeamGlow.on()) {
            root.then(Commands.literal("glow").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Msg.send(p, TeamGlow.toggle(p.getUUID()) ? "glow.on" : "glow.off");
                return 1;
            }));
        }
        if (TeamPing.on()) {
            root.then(Commands.literal("ping")
                    .executes(c -> done(c, TeamPing.ping(c.getSource().getPlayerOrException(), null)))
                    .then(Commands.argument("note", StringArgumentType.greedyString())
                            .executes(c -> done(c, TeamPing.ping(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "note"))))));
        }
        if (Features.on(Features.MOTD)) {
            root.then(Commands.literal("motd")
                    .executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        Team t = TeamStore.of(p.getUUID());
                        if (t == null) return fail(c, "error.not_in_team");
                        if (t.motd.isEmpty()) Msg.send(p, "motd.none");
                        else TeamService.showMotd(p, t);
                        return 1;
                    })
                    .then(Commands.literal("clear").executes(c -> done(c, TeamService.setMotd(c.getSource().getPlayerOrException().getUUID(), ""))))
                    .then(Commands.argument("text", StringArgumentType.greedyString())
                            .executes(c -> done(c, TeamService.setMotd(c.getSource().getPlayerOrException().getUUID(), StringArgumentType.getString(c, "text"))))));
        }
        if (Features.on(Features.MEMBER_NOTES)) {
            root.then(Commands.literal("note").then(Commands.argument("player", StringArgumentType.word()).suggests(MEMBERS)
                    .executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        Team t = TeamStore.of(p.getUUID());
                        if (t == null) return fail(c, "error.not_in_team");
                        if (!t.can(p.getUUID(), TeamPerm.MEMBER_NOTES)) return fail(c, "error.no_rank_permission");
                        UUID target = member(p, StringArgumentType.getString(c, "player"));
                        if (target == null) return fail(c, "error.not_member");
                        String note = t.members.get(target).note;
                        Msg.send(p, note.isEmpty() ? "note.none" : "note.show", "player", TeamService.nameOf(target), "note", note);
                        return 1;
                    })
                    .then(Commands.literal("clear").executes(c -> note(c, "")))
                    .then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> note(c, StringArgumentType.getString(c, "text"))))));
        }
        if (TeamService.requestsOn()) {
            root.then(Commands.literal("request").then(Commands.argument("team", StringArgumentType.word()).suggests(TEAMS).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                if (t == null) return fail(c, "error.no_such_team");
                boolean wasOpen = t.open && Features.on(Features.OPEN_JOIN);
                String err = TeamService.request(p, t);
                if (err != null) return fail(c, err);
                if (!wasOpen) Msg.send(p, "request.sent", "team", t.name);
                return 1;
            })));
            SuggestionProvider<CommandSourceStack> requesters = (c, b) -> {
                ServerPlayer p = c.getSource().getPlayer();
                Team t = p == null ? null : TeamStore.of(p.getUUID());
                List<String> names = new ArrayList<>();
                if (t != null) for (UUID u : TeamService.requests(t)) names.add(TeamService.nameOf(u));
                return SharedSuggestionProvider.suggest(names, b);
            };
            root.then(Commands.literal("requests")
                    .executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        Team t = TeamStore.of(p.getUUID());
                        if (t == null) return fail(c, "error.not_in_team");
                        if (!t.can(p.getUUID(), TeamPerm.INVITE)) return fail(c, "error.no_rank_permission");
                        List<UUID> list = TeamService.requests(t);
                        Msg.send(p, "request.list_header", "count", list.size());
                        for (UUID u : list) {
                            String name = TeamService.nameOf(u);
                            p.sendSystemMessage(Msg.text("request.list_line", "player", name).append(" ")
                                    .append(Msg.button("request.accept_button", "request.accept_hover", "/team requests accept " + name, "player", name)).append(" ")
                                    .append(Msg.button("request.deny_button", "request.deny_hover", "/team requests deny " + name, "player", name)));
                        }
                        return 1;
                    })
                    .then(Commands.literal("accept").then(Commands.argument("player", StringArgumentType.word()).suggests(requesters)
                            .executes(c -> answer(c, true))))
                    .then(Commands.literal("deny").then(Commands.argument("player", StringArgumentType.word()).suggests(requesters)
                            .executes(c -> answer(c, false)))));
            root.then(Commands.literal("block").then(Commands.argument("player", StringArgumentType.word())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b))
                    .executes(c -> block(c, true))));
            root.then(Commands.literal("unblock").then(Commands.argument("player", StringArgumentType.word())
                    .suggests((c, b) -> {
                        ServerPlayer p = c.getSource().getPlayer();
                        Team t = p == null ? null : TeamStore.of(p.getUUID());
                        List<String> names = new ArrayList<>();
                        if (t != null) for (UUID u : t.blocked) names.add(TeamService.nameOf(u));
                        return SharedSuggestionProvider.suggest(names, b);
                    })
                    .executes(c -> block(c, false))));
            root.then(Commands.literal("blocklist").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Team t = TeamStore.of(p.getUUID());
                if (t == null) return fail(c, "error.not_in_team");
                if (!t.can(p.getUUID(), TeamPerm.BLOCKLIST)) return fail(c, "error.no_rank_permission");
                List<String> names = new ArrayList<>();
                for (UUID u : t.blocked) names.add(TeamService.nameOf(u));
                Msg.send(p, "block.list", "count", names.size(), "players", names.isEmpty() ? "-" : String.join(", ", names));
                return 1;
            }));
        }

        if (Score.on() || Levels.on()) {
            root.then(Commands.literal("level")
                    .executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        Team t = TeamStore.of(p.getUUID());
                        if (t == null) return fail(c, "error.not_in_team");
                        level(c.getSource(), t);
                        return 1;
                    })
                    .then(Commands.argument("team", StringArgumentType.word()).suggests(TEAMS).executes(c -> {
                        Team t = TeamStore.byName(StringArgumentType.getString(c, "team"));
                        if (t == null) return fail(c, "error.no_such_team");
                        level(c.getSource(), t);
                        return 1;
                    })));
        }
        if (Leaderboard.on()) {
            root.then(Commands.literal("top").requires(s -> Perm.has(s, Perm.TOP))
                    .executes(c -> top(c, Leaderboard.defaultStat(), 1))
                    .then(Commands.argument("page", IntegerArgumentType.integer(1))
                            .executes(c -> top(c, Leaderboard.defaultStat(), IntegerArgumentType.getInteger(c, "page"))))
                    .then(Commands.argument("stat", StringArgumentType.word())
                            .suggests((c, b) -> SharedSuggestionProvider.suggest(Leaderboard.ids(), b))
                            .executes(c -> top(c, Leaderboard.Stat.byId(StringArgumentType.getString(c, "stat")), 1))
                            .then(Commands.argument("page", IntegerArgumentType.integer(1))
                                    .executes(c -> top(c, Leaderboard.Stat.byId(StringArgumentType.getString(c, "stat")), IntegerArgumentType.getInteger(c, "page"))))));
        }

        d.register(root);
    }

    /** Success when err is null; "" means the action already told the player why it didn't happen. */
    private static int done(CommandContext<CommandSourceStack> c, String err) {
        if (err == null) return 1;
        if (err.isEmpty()) return 0;
        return fail(c, err);
    }

    static void level(CommandSourceStack s, Team t) {
        Msg.send(s, "level.header", "tag", t.coloredTag(), "team", t.name);
        if (Score.on()) Msg.send(s, "level.score", "score", t.score);
        if (Levels.on()) {
            int l = Levels.of(t);
            Msg.send(s, "level.level", "level", l, "max", Levels.max());
            long next = Levels.nextNeed(t);
            if (next < 0) Msg.send(s, "level.top_level");
            else Msg.send(s, "level.next_score", "have", t.score, "need", next, "level", l + 1);
            Msg.send(s, "level.perks", "members", TeamService.maxMembers(t), "warps", TeamHomes.maxWarps(t));
        }
        List<String> buffs = TeamBuffs.active(t);
        if (!buffs.isEmpty()) Msg.send(s, "level.buffs", "buffs", String.join(", ", buffs));
    }

    private static int top(CommandContext<CommandSourceStack> c, Leaderboard.Stat stat, int page) {
        if (stat == null || !stat.shown()) return fail(c, "error.unknown_stat");
        CommandSourceStack s = c.getSource();
        List<Team> all = Leaderboard.top(stat);
        int size = Settings.topPageSize();
        int pages = Math.max(1, (all.size() + size - 1) / size);
        page = Math.min(page, pages);
        Msg.send(s, "level.top_header", "stat", Msg.raw("stat." + stat.id), "page", page, "pages", pages);
        for (int i = (page - 1) * size; i < Math.min(all.size(), page * size); i++) {
            Team t = all.get(i);
            Msg.send(s, "level.top_line", "pos", i + 1, "tag", t.coloredTag(), "team", t.name, "value", Leaderboard.shown(t, stat),
                    "stat", Msg.raw("stat." + stat.id), "level", Levels.of(t));
        }
        if (all.isEmpty()) Msg.send(s, "level.top_empty");
        return 1;
    }

    private static int note(CommandContext<CommandSourceStack> c, String text) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        UUID target = member(p, StringArgumentType.getString(c, "player"));
        if (target == null) return fail(c, "error.not_member");
        String err = TeamService.setNote(p.getUUID(), target, text);
        if (err != null) return fail(c, err);
        Msg.send(p, text.isEmpty() ? "note.cleared" : "note.set", "player", TeamService.nameOf(target));
        return 1;
    }

    private static int answer(CommandContext<CommandSourceStack> c, boolean accept) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        UUID target = TeamService.idOf(StringArgumentType.getString(c, "player"));
        if (target == null) return fail(c, "error.no_request");
        return done(c, TeamService.answerRequest(p.getUUID(), target, accept));
    }

    private static int block(CommandContext<CommandSourceStack> c, boolean block) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        return done(c, TeamService.block(p.getUUID(), TeamService.idOf(StringArgumentType.getString(c, "player")), block));
    }

    private static void chat(CommandDispatcher<CommandSourceStack> d, String cmd, String channel) {
        d.register(Commands.literal(cmd)
                .requires(s -> Perm.has(s, Perm.CHAT))
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (TeamStore.of(p.getUUID()) == null) return fail(c, "error.not_in_team");
                    if (!TeamChat.channelOn(channel) || !Features.on(Features.CHAT_TOGGLE)) return fail(c, "error.feature_off");
                    String now = TeamChat.toggle(p.getUUID(), channel);
                    Msg.send(p, now.isEmpty() ? "chat.toggle_public" : "chat.toggle_" + now);
                    return 1;
                })
                .then(Commands.argument("message", StringArgumentType.greedyString()).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    String err = TeamChat.send(p, channel, StringArgumentType.getString(c, "message"));
                    return err != null ? fail(c, err) : 1;
                })));
    }

    // ---------- helpers ----------

    @SuppressWarnings("SameReturnValue") // a command result
    private static int menu(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (Features.on(Features.MENU)) {
            TeamMenu.show(p);
            return 1;
        }
        Msg.send(p, "team.help");
        return 1;
    }

    private static int create(CommandContext<CommandSourceStack> c, String name, String tag) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String err = TeamService.create(p, name, tag);
        if (err != null) return fail(c, err);
        Team t = TeamStore.of(p.getUUID());
        if (t != null) Msg.send(p, "team.created", "team", t.name, "tag", t.coloredTag());
        return 1;
    }

    private static int promote(CommandContext<CommandSourceStack> c, boolean up) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        UUID target = member(p, StringArgumentType.getString(c, "player"));
        if (target == null) return fail(c, "error.not_member");
        String err = TeamService.promote(p.getUUID(), target, up);
        return err != null ? fail(c, err) : 1;
    }

    private static int joinMode(CommandContext<CommandSourceStack> c, boolean open) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return fail(c, "error.not_in_team");
        if (!p.getUUID().equals(t.leader())) return fail(c, "error.leader_only");
        if (open && !Features.on(Features.OPEN_JOIN)) return fail(c, "error.feature_off");
        t.open = open;
        TeamStore.markDirty();
        TeamService.tell(t, open ? "team.now_open" : "team.now_invite_only");
        return 1;
    }

    private static int friendlyFire(CommandContext<CommandSourceStack> c, boolean on) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return fail(c, "error.not_in_team");
        if (!p.getUUID().equals(t.leader())) return fail(c, "error.leader_only");
        t.friendlyFire = on;
        TeamStore.markDirty();
        TeamService.tell(t, on ? "team.ff_on" : "team.ff_off");
        return 1;
    }

    /** A member of the sender's team by name. */
    static UUID member(ServerPlayer p, String name) {
        Team t = TeamStore.of(p.getUUID());
        if (t == null) return null;
        for (UUID m : t.members.keySet()) if (TeamService.nameOf(m).equalsIgnoreCase(name)) return m;
        return null;
    }

    static void info(CommandSourceStack s, Team t) {
        Msg.send(s, "info.header", "tag", t.coloredTag(), "team", t.name);
        Msg.send(s, "info.leader", "player", t.leader() == null ? "-" : TeamService.nameOf(t.leader()));
        Msg.send(s, "info.members", "count", t.members.size(), "max", TeamService.maxMembers(t));
        for (TeamRank r : t.ranks) {
            List<String> names = new ArrayList<>();
            for (UUID m : t.sortedMembers()) if (r == t.rankOf(m)) names.add(TeamService.nameOf(m));
            if (!names.isEmpty() && !TeamRank.LEADER.equals(r.id)) Msg.send(s, "info.rank_line", "rank", r.name, "players", String.join(", ", names));
        }
        List<String> allies = new ArrayList<>();
        for (UUID a : t.allies) {
            Team at = TeamStore.get(a);
            if (at != null) allies.add(at.name);
        }
        Msg.send(s, "info.allies", "allies", allies.isEmpty() ? "-" : String.join(", ", allies));
        Msg.send(s, "info.join", "mode", Msg.raw(t.open ? "team.open" : "team.invite_only"));
        if (Levels.on()) Msg.send(s, "info.level", "level", Levels.of(t));
        if (Score.on()) Msg.send(s, "info.score", "score", t.score);
        Msg.send(s, "info.stats", "kills", t.kills, "deaths", t.deaths, "mob_kills", t.mobKills, "boss_kills", t.bossKills);
    }

    static int fail(CommandContext<CommandSourceStack> c, String key) {
        Msg.fail(c.getSource(), key);
        return 0;
    }

}
