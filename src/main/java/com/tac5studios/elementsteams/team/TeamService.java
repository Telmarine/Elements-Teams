package com.tac5studios.elementsteams.team;

import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.api.TeamsAPI;
import com.tac5studios.elementsteams.bank.Bank;
import com.tac5studios.elementsteams.chat.TagDisplay;
import com.tac5studios.elementsteams.chat.TeamChat;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.discord.Webhook;
import com.tac5studios.elementsteams.messages.Msg;
import com.tac5studios.elementsteams.perms.Perm;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything that changes a team. Each action checks its rules and returns null when it worked,
 * or a messages.toml key explaining why not (the caller sends it).
 */
public final class TeamService {

    /** player -> (team -> invite expiry in ms). Invites are for online players and are not saved. */
    private static final Map<UUID, Map<UUID, Long>> INVITES = new HashMap<>();

    private TeamService() {}

    // ---------- names ----------

    public static String checkName(String name, UUID except) {
        if (name == null) return "error.name_length";
        String n = name.trim();
        if (n.length() < Settings.nameMin() || n.length() > Settings.nameMax()) return "error.name_length";
        if (!n.matches("[A-Za-z0-9_]+")) return "error.name_chars";
        if (Settings.blocked(n)) return "error.blocked_word";
        Team other = TeamStore.byName(n);
        if (other != null && !other.id.equals(except)) return "error.name_taken";
        return null;
    }

    public static String checkTag(String tag, UUID except) {
        if (tag == null || tag.isEmpty() || tag.length() > Settings.tagMax()) return "error.tag_length";
        if (!tag.matches("[A-Za-z0-9]+")) return "error.tag_chars";
        if (Settings.blocked(tag)) return "error.blocked_word";
        if (TeamStore.tagTaken(tag, except)) return "error.tag_taken";
        return null;
    }

    /** A tag made from the team name: its first letters and digits, upper case. */
    public static String tagFrom(String name, UUID except) {
        String letters = name.replaceAll("[^A-Za-z0-9]", "").toUpperCase(java.util.Locale.ROOT);
        String base = letters.substring(0, Math.min(Settings.tagMax(), letters.length()));
        if (base.isEmpty()) base = "T";
        String tag = base;
        for (int i = 2; TeamStore.tagTaken(tag, except) && i < 100; i++) {
            String n = String.valueOf(i);
            tag = base.substring(0, Math.max(1, Math.min(base.length(), Settings.tagMax() - n.length()))) + n;
        }
        return tag;
    }

    public static int maxMembers(Team t) {
        UUID leader = t.leader();
        int v = leader == null ? -1 : Perm.size(leader);
        return (v >= 1 ? v : Settings.maxMembers()) + com.tac5studios.elementsteams.progress.Levels.extraMembers(t);
    }

    // ---------- create / join / leave ----------

    public static String create(ServerPlayer player, String name, String tag) {
        if (!Features.on(Features.TEAMS, Features.CREATE)) return "error.create_off";
        if (TeamStore.of(player.getUUID()) != null) return "error.already_in_team";
        String bad = checkName(name, null);
        if (bad != null) return bad;
        if (tag == null || tag.isBlank()) tag = tagFrom(name, null);
        bad = checkTag(tag, null);
        if (bad != null) return bad;

        Team t = new Team();
        t.id = UUID.randomUUID();
        t.name = name.trim();
        t.tag = tag;
        t.color = Settings.defaultColor();
        t.created = System.currentTimeMillis();
        t.ranks.add(new TeamRank(TeamRank.LEADER, Settings.rankName("leader", "Leader"), new LinkedHashSet<>()));
        t.ranks.add(new TeamRank("officer", Settings.rankName("officer", "Officer"), new LinkedHashSet<>(Settings.rankPerms("officer"))));
        t.ranks.add(new TeamRank("member", Settings.rankName("member", "Member"), new LinkedHashSet<>(Settings.rankPerms("member"))));
        t.members.put(player.getUUID(), new Member(TeamRank.LEADER, System.currentTimeMillis()));
        t.members.get(player.getUUID()).lastSeen = System.currentTimeMillis();
        t.dataVersion = 2;
        TeamStore.put(t);
        INVITES.remove(player.getUUID());
        clearRequests(player.getUUID());
        TagDisplay.refresh(player.getUUID());
        ElementsTeams.LOGGER.info("[Teams] {} created team {}.", player.getGameProfile().getName(), t.name);
        Webhook.post("created", "team", t.name, "player", player.getGameProfile().getName());
        return null;
    }

    /**
     * Makes a team from another mod's saved data (/teams import). members maps each player to "leader", "officer"
     * or "member"; exactly one leader is expected. Name and tag must already be checked.
     */
    public static Team importTeam(String name, String tag, String color, java.util.LinkedHashMap<UUID, String> members, boolean open, Spot home) {
        Team t = new Team();
        t.id = UUID.randomUUID();
        t.name = name;
        t.tag = tag;
        t.color = color == null ? Settings.defaultColor() : color;
        t.open = open;
        t.home = home;
        t.created = System.currentTimeMillis();
        t.ranks.add(new TeamRank(TeamRank.LEADER, Settings.rankName("leader", "Leader"), new LinkedHashSet<>()));
        t.ranks.add(new TeamRank("officer", Settings.rankName("officer", "Officer"), new LinkedHashSet<>(Settings.rankPerms("officer"))));
        t.ranks.add(new TeamRank("member", Settings.rankName("member", "Member"), new LinkedHashSet<>(Settings.rankPerms("member"))));
        long now = System.currentTimeMillis();
        int i = 0;
        for (var e : members.entrySet()) t.members.put(e.getKey(), new Member(e.getValue(), now + i++));
        t.dataVersion = 2;
        TeamStore.put(t);
        for (UUID m : members.keySet()) TagDisplay.refresh(m);
        return t;
    }

    /** Allies two teams straight away (imports), within max_allies. */
    public static boolean forceAlly(Team a, Team b) {
        if (a == b || a.allies.contains(b.id)) return false;
        if (a.allies.size() >= Settings.maxAllies() || b.allies.size() >= Settings.maxAllies()) return false;
        a.allies.add(b.id);
        b.allies.add(a.id);
        TeamStore.markDirty();
        return true;
    }

    public static String invite(ServerPlayer from, ServerPlayer to) {
        Team t = TeamStore.of(from.getUUID());
        if (t == null) return "error.not_in_team";
        if (!t.can(from.getUUID(), TeamPerm.INVITE)) return "error.no_rank_permission";
        if (TeamStore.of(to.getUUID()) != null) return "error.target_in_team";
        if (t.blocked.contains(to.getUUID())) return "error.target_blocked";
        if (t.members.size() >= maxMembers(t)) return "error.team_full";
        INVITES.computeIfAbsent(to.getUUID(), k -> new HashMap<>())
                .put(t.id, System.currentTimeMillis() + Settings.inviteSeconds() * 1000L);
        return null;
    }

    public static boolean invited(UUID player, Team t) {
        Map<UUID, Long> m = INVITES.get(player);
        if (m == null) return false;
        Long until = m.get(t.id);
        return until != null && until > System.currentTimeMillis();
    }

    /** Teams that invited this player (still valid). */
    public static List<Team> invitesFor(UUID player) {
        List<Team> out = new ArrayList<>();
        Map<UUID, Long> m = INVITES.get(player);
        if (m == null) return out;
        long now = System.currentTimeMillis();
        m.entrySet().removeIf(e -> e.getValue() <= now || TeamStore.get(e.getKey()) == null);
        for (UUID id : m.keySet()) out.add(TeamStore.get(id));
        return out;
    }

    public static String join(ServerPlayer player, Team t) {
        if (TeamStore.of(player.getUUID()) != null) return "error.already_in_team";
        if (t.blocked.contains(player.getUUID())) return "error.blocked";
        boolean open = t.open && Features.on(Features.TEAMS, Features.OPEN_JOIN);
        if (!open && !invited(player.getUUID(), t)) return requestsOn() ? "error.not_invited_request" : "error.not_invited";
        if (t.members.size() >= maxMembers(t)) return "error.team_full";
        addMember(t, player.getUUID());
        return null;
    }

    /** Puts a player in the team at the lowest rank and tells everyone. */
    private static void addMember(Team t, UUID player) {
        Member m = new Member(t.lowest().id, System.currentTimeMillis());
        m.lastSeen = m.joined;
        t.members.put(player, m);
        TeamStore.link(player, t);
        INVITES.remove(player);
        clearRequests(player);
        TagDisplay.refresh(player);
        String name = nameOf(player);
        tell(t, "team.joined", "player", name);
        Webhook.post("joined", "team", t.name, "player", name);
        ServerPlayer p = online(player);
        if (p != null) {
            showMotd(p, t);
            com.tac5studios.elementsteams.hooks.QuestHook.joined(p);
        }
    }

    // ---------- join requests ----------

    public static boolean requestsOn() {
        return Features.on(Features.TEAMS, Features.REQUESTS);
    }

    /** Ask to join an invite-only team. Officers who can invite are told; they accept or deny. */
    public static String request(ServerPlayer player, Team t) {
        if (!requestsOn()) return "error.feature_off";
        if (TeamStore.of(player.getUUID()) != null) return "error.already_in_team";
        if (t.blocked.contains(player.getUUID())) return "error.blocked";
        if (t.open && Features.on(Features.OPEN_JOIN)) return join(player, t);
        if (t.members.size() >= maxMembers(t)) return "error.team_full";
        expireRequests(t);
        if (t.requests.containsKey(player.getUUID())) return "error.already_requested";
        t.requests.put(player.getUUID(), System.currentTimeMillis());
        TeamStore.markDirty();
        String name = player.getGameProfile().getName();
        Component line = Msg.text("request.received", "player", name).append(" ")
                .append(Msg.button("request.accept_button", "request.accept_hover", "/team requests accept " + name, "player", name)).append(" ")
                .append(Msg.button("request.deny_button", "request.deny_hover", "/team requests deny " + name, "player", name));
        for (UUID m : t.members.keySet()) {
            ServerPlayer p = online(m);
            if (p != null && t.can(m, TeamPerm.INVITE)) p.sendSystemMessage(line);
        }
        return null;
    }

    /** Requests still open (old ones are dropped). */
    public static java.util.List<UUID> requests(Team t) {
        expireRequests(t);
        return new ArrayList<>(t.requests.keySet());
    }

    private static void expireRequests(Team t) {
        long cut = System.currentTimeMillis() - Settings.requestHours() * 3_600_000L;
        if (t.requests.values().removeIf(at -> at < cut)) TeamStore.markDirty();
    }

    /** A player who joined or made a team has no open requests anywhere any more. */
    private static void clearRequests(UUID player) {
        for (Team o : TeamStore.all()) if (o.requests.remove(player) != null) TeamStore.markDirty();
    }

    public static String answerRequest(UUID actor, UUID target, boolean accept) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!t.can(actor, TeamPerm.INVITE)) return "error.no_rank_permission";
        expireRequests(t);
        if (t.requests.remove(target) == null) return "error.no_request";
        TeamStore.markDirty();
        String name = nameOf(target);
        ServerPlayer p = online(target);
        if (!accept) {
            tellAllowed(t, TeamPerm.INVITE, "request.denied", "player", name);
            if (p != null) Msg.send(p, "request.you_were_denied", "team", t.name);
            return null;
        }
        if (TeamStore.of(target) != null) return "error.target_in_team";
        if (t.members.size() >= maxMembers(t)) return "error.team_full";
        addMember(t, target);
        return null;
    }

    // ---------- blocklist ----------

    public static String block(UUID actor, UUID target, boolean block) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!requestsOn()) return "error.feature_off";
        if (!t.can(actor, TeamPerm.BLOCKLIST)) return "error.no_rank_permission";
        if (target == null) return "error.no_such_player";
        if (block) {
            if (t.members.containsKey(target)) return "error.block_member";
            if (t.blocked.size() >= Settings.maxBlocked()) return "error.blocklist_full";
            if (!t.blocked.add(target)) return "error.already_blocked";
            t.requests.remove(target);
            Map<UUID, Long> inv = INVITES.get(target);
            if (inv != null) inv.remove(t.id);
        } else if (!t.blocked.remove(target)) {
            return "error.not_blocked";
        }
        TeamStore.markDirty();
        tellAllowed(t, TeamPerm.BLOCKLIST, block ? "block.blocked" : "block.unblocked", "player", nameOf(target), "by", nameOf(actor));
        return null;
    }

    // ---------- message of the day and notes ----------

    public static String setMotd(UUID actor, String text) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!Features.on(Features.TEAMS, Features.MOTD)) return "error.feature_off";
        if (!t.can(actor, TeamPerm.SET_MOTD)) return "error.no_rank_permission";
        String m = text == null ? "" : text.trim();
        if (m.length() > Settings.motdMax()) return "error.motd_length";
        t.motd = m;
        TeamStore.markDirty();
        if (m.isEmpty()) tell(t, "motd.cleared", "player", nameOf(actor));
        else for (UUID u : t.members.keySet()) showMotd(online(u), t);
        return null;
    }

    /** Shows the message of the day to one member (nothing when there's none). */
    public static void showMotd(ServerPlayer p, Team t) {
        if (p == null || t == null || t.motd == null || t.motd.isEmpty() || !Features.on(Features.TEAMS, Features.MOTD)) return;
        p.sendSystemMessage(Msg.text("motd.show", "team", t.name, "tag", t.coloredTag()).append(com.tac5studios.elementsteams.util.Text.color(t.motd)));
    }

    public static String setNote(UUID actor, UUID target, String text) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!Features.on(Features.TEAMS, Features.MEMBER_NOTES)) return "error.feature_off";
        if (!t.can(actor, TeamPerm.MEMBER_NOTES)) return "error.no_rank_permission";
        Member m = t.members.get(target);
        if (m == null) return "error.not_member";
        String n = text == null ? "" : text.trim();
        if (n.length() > Settings.noteMax()) return "error.note_length";
        m.note = n;
        TeamStore.markDirty();
        return null;
    }

    /** Leave the team. A leader's place goes to the next highest rank; the last member leaving disbands it. */
    public static String leave(UUID player) {
        Team t = TeamStore.of(player);
        if (t == null) return "error.not_in_team";
        String name = nameOf(player);
        removeMember(t, player);
        if (t.members.isEmpty()) {
            disband(t, player, "left");
            return null;
        }
        tell(t, "team.left", "player", name);
        Webhook.post("left", "team", t.name, "player", name);
        return null;
    }

    public static String kick(UUID actor, UUID target) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!t.members.containsKey(target)) return "error.not_member";
        if (actor.equals(target)) return "error.self";
        if (!t.can(actor, TeamPerm.KICK)) return "error.no_rank_permission";
        if (t.level(target) <= t.level(actor)) return "error.rank_not_lower";
        String name = nameOf(target);
        removeMember(t, target);
        tell(t, "team.kicked", "player", name);
        Webhook.post("left", "team", t.name, "player", name);
        ServerPlayer p = online(target);
        if (p != null) Msg.send(p, "team.you_were_kicked", "team", t.name);
        return null;
    }

    private static void removeMember(Team t, UUID player) {
        boolean wasLeader = player.equals(t.leader());
        t.members.remove(player);
        TeamStore.unlink(player);
        TeamChat.clear(player);
        TagDisplay.refresh(player);
        if (wasLeader && !t.members.isEmpty()) {
            UUID next = t.sortedMembers().getFirst();
            t.members.get(next).rank = TeamRank.LEADER;
            tell(t, "team.new_leader", "player", nameOf(next));
        }
        TeamStore.markDirty();
    }

    // ---------- ranks of members ----------

    public static String promote(UUID actor, UUID target, boolean up) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!t.members.containsKey(target)) return "error.not_member";
        if (actor.equals(target)) return "error.self";
        if (!t.can(actor, TeamPerm.PROMOTE)) return "error.no_rank_permission";
        int actorLevel = t.level(actor), level = t.level(target);
        if (level <= actorLevel) return "error.rank_not_lower";
        int next = up ? level - 1 : level + 1;
        // Leader rank only through /team transfer; nobody gets raised to the actor's own rank.
        if (up && (next <= 0 || next <= actorLevel)) return "error.rank_limit";
        if (!up && next >= t.ranks.size()) return "error.rank_limit";
        TeamRank r = t.ranks.get(next);
        t.members.get(target).rank = r.id;
        TeamStore.markDirty();
        tell(t, up ? "team.promoted" : "team.demoted", "player", nameOf(target), "rank", r.name);
        return null;
    }

    public static String setRank(Team t, UUID target, String rankId) {
        TeamRank r = t.rank(rankId);
        if (r == null || r.isLeader()) return "error.rank_limit";
        Member m = t.members.get(target);
        if (m == null) return "error.not_member";
        if (TeamRank.LEADER.equals(m.rank)) return "error.rank_not_lower";
        m.rank = r.id;
        TeamStore.markDirty();
        return null;
    }

    public static String transfer(UUID leader, UUID target) {
        Team t = TeamStore.of(leader);
        if (t == null) return "error.not_in_team";
        if (!leader.equals(t.leader())) return "error.leader_only";
        if (!Features.on(Features.TEAMS, Features.TRANSFER)) return "error.feature_off";
        if (!t.members.containsKey(target) || leader.equals(target)) return "error.not_member";
        forceLeader(t, target);
        return null;
    }

    /** Makes someone leader; the old leader drops to the rank just below. */
    public static void forceLeader(Team t, UUID target) {
        UUID old = t.leader();
        if (old != null && !old.equals(target)) t.members.get(old).rank = t.ranks.size() > 1 ? t.ranks.get(1).id : TeamRank.LEADER;
        t.members.get(target).rank = TeamRank.LEADER;
        TeamStore.markDirty();
        tell(t, "team.new_leader", "player", nameOf(target));
    }

    // ---------- disband ----------

    /** Disbands a team: bank refunds, chest to the leader, other mods told (Claims removes team claims), then it's gone. */
    public static void disband(Team t, UUID by, String why) {
        disband(t, by, why, "disbanded");
    }

    /** @param event the Discord webhook event: "disbanded" or "auto_disbanded" */
    public static void disband(Team t, UUID by, String why, String event) {
        UUID chestTo = t.leader() != null ? t.leader() : by;
        List<UUID> members = new ArrayList<>(t.members.keySet());
        if (by != null && !members.contains(by)) members.add(by); // the last member who just left still gets their share
        tell(t, "team.disbanded", "team", t.name);
        if (by != null && !t.members.containsKey(by)) {
            ServerPlayer p = online(by);
            if (p != null) Msg.send(p, "team.disbanded", "team", t.name);
        }
        Bank.onDisband(t, members);
        com.tac5studios.elementsteams.chest.TeamChest.onDisband(t, chestTo);
        for (UUID m : t.members.keySet()) TeamChat.clear(m);
        TeamStore.remove(t);
        for (UUID m : members) TagDisplay.refresh(m);
        TeamsAPI.fireDisband(t.id);
        ElementsTeams.LOGGER.info("[Teams] Team {} disbanded ({}).", t.name, why);
        Webhook.post(event, "team", t.name, "days", Settings.disbandDays());
    }

    // ---------- settings ----------

    public static String rename(Team t, String name) {
        String bad = checkName(name, t.id);
        if (bad != null) return bad;
        t.name = name.trim();
        TeamStore.markDirty();
        refreshAll(t);
        return null;
    }

    public static String setTag(Team t, String tag) {
        String bad = checkTag(tag, t.id);
        if (bad != null) return bad;
        t.tag = tag;
        TeamStore.markDirty();
        refreshAll(t);
        return null;
    }

    public static void setColor(Team t, String color) {
        t.color = color;
        TeamStore.markDirty();
        refreshAll(t);
    }

    public static void refreshAll(Team t) {
        for (UUID m : t.members.keySet()) TagDisplay.refresh(m);
    }

    // ---------- allies ----------

    /** Ask another team to ally, or accept their request. Returns null and fills nothing on success. */
    public static String ally(UUID actor, Team other) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!Features.on(Features.ALLIES)) return "error.feature_off";
        if (!t.can(actor, TeamPerm.MANAGE_ALLIES)) return "error.no_rank_permission";
        if (other == null || other.id.equals(t.id)) return "error.no_such_team";
        if (t.allies.contains(other.id)) return "error.already_allies";
        if (t.allies.size() >= Settings.maxAllies() || other.allies.size() >= Settings.maxAllies()) return "error.max_allies";
        if (t.allyRequests.contains(other.id)) {
            t.allyRequests.remove(other.id);
            other.allyRequests.remove(t.id);
            t.allies.add(other.id);
            other.allies.add(t.id);
            TeamStore.markDirty();
            tell(t, "ally.now_allies", "team", other.name);
            tell(other, "ally.now_allies", "team", t.name);
            Webhook.post("allied", "team", t.name, "other", other.name);
            return null;
        }
        other.allyRequests.add(t.id);
        TeamStore.markDirty();
        tell(t, "ally.request_sent", "team", other.name);
        tellAllowed(other, TeamPerm.MANAGE_ALLIES, "ally.request_received", "team", t.name);
        return null;
    }

    public static String unally(UUID actor, Team other) {
        Team t = TeamStore.of(actor);
        if (t == null) return "error.not_in_team";
        if (!t.can(actor, TeamPerm.MANAGE_ALLIES)) return "error.no_rank_permission";
        if (other == null) return "error.no_such_team";
        if (!t.allies.remove(other.id) & !t.allyRequests.remove(other.id) & !other.allyRequests.remove(t.id)) return "error.not_allies";
        other.allies.remove(t.id);
        TeamStore.markDirty();
        tell(t, "ally.ended", "team", other.name);
        tell(other, "ally.ended", "team", t.name);
        Webhook.post("unallied", "team", t.name, "other", other.name);
        return null;
    }

    public static boolean allied(UUID a, UUID b) {
        Team ta = TeamStore.of(a), tb = TeamStore.of(b);
        return ta != null && tb != null && ta.allies.contains(tb.id);
    }

    // ---------- team ranks ----------

    public static String addRank(Team t, String name) {
        if (name == null || name.isBlank() || name.length() > 16) return "error.rank_name";
        for (TeamRank r : t.ranks) if (r.name.equalsIgnoreCase(name)) return "error.rank_name";
        String id;
        int i = t.ranks.size();
        do {
            id = "rank" + i++;
        } while (t.rank(id) != null);
        // New ranks go just above the lowest rank with no permissions.
        t.ranks.add(t.ranks.size() - 1, new TeamRank(id, name.trim(), new LinkedHashSet<>()));
        TeamStore.markDirty();
        return null;
    }

    public static String renameRank(Team t, TeamRank r, String name) {
        if (name == null || name.isBlank() || name.length() > 16) return "error.rank_name";
        for (TeamRank o : t.ranks) if (o != r && o.name.equalsIgnoreCase(name)) return "error.rank_name";
        r.name = name.trim();
        TeamStore.markDirty();
        return null;
    }

    /** Deletes a rank; its members drop to the rank below (or the lowest rank). */
    public static String deleteRank(Team t, TeamRank r) {
        if (r.isLeader() || t.ranks.size() <= 2) return "error.rank_keep";
        int idx = t.ranks.indexOf(r);
        TeamRank to = idx + 1 < t.ranks.size() ? t.ranks.get(idx + 1) : t.ranks.get(idx - 1);
        for (Member m : t.members.values()) if (r.id.equals(m.rank)) m.rank = to.id;
        t.ranks.remove(r);
        TeamStore.markDirty();
        return null;
    }

    /** Moves a rank up or down. The Leader rank never moves and nothing goes above it. */
    public static void moveRank(Team t, TeamRank r, boolean up) {
        int idx = t.ranks.indexOf(r);
        int to = up ? idx - 1 : idx + 1;
        if (r.isLeader() || to < 1 || to >= t.ranks.size()) return;
        t.ranks.remove(idx);
        t.ranks.add(to, r);
        TeamStore.markDirty();
    }

    public static void togglePerm(TeamRank r, TeamPerm p) {
        if (r.isLeader()) return;
        if (!r.perms.remove(p.id())) r.perms.add(p.id());
        TeamStore.markDirty();
    }

    // ---------- helpers ----------

    public static MinecraftServer server() {
        return TeamStore.server();
    }

    @SuppressWarnings("resource") // the server outlives every call
    public static ServerPlayer online(UUID id) {
        MinecraftServer s = server();
        return s == null ? null : s.getPlayerList().getPlayer(id);
    }

    @SuppressWarnings("resource") // the server outlives every call
    public static String nameOf(UUID id) {
        ServerPlayer p = online(id);
        if (p != null) return p.getGameProfile().getName();
        MinecraftServer s = server();
        if (s != null && s.getProfileCache() != null) {
            var prof = s.getProfileCache().get(id);
            if (prof.isPresent()) return prof.get().getName();
        }
        return id.toString().substring(0, 8);
    }

    @SuppressWarnings("resource") // the server outlives every call
    public static UUID idOf(String name) {
        MinecraftServer s = server();
        if (s == null) return null;
        ServerPlayer p = s.getPlayerList().getPlayerByName(name);
        if (p != null) return p.getUUID();
        if (s.getProfileCache() != null) {
            var prof = s.getProfileCache().get(name);
            if (prof.isPresent()) return prof.get().getId();
        }
        return null;
    }

    /** Message every online member. */
    public static void tell(Team t, String key, Object... pairs) {
        if (!Msg.on(key)) return;
        Component c = Msg.text(key, pairs);
        for (UUID m : t.members.keySet()) {
            ServerPlayer p = online(m);
            if (p != null) p.sendSystemMessage(c);
        }
    }

    /** Message online members whose rank has this permission. */
    public static void tellAllowed(Team t, TeamPerm perm, String key, Object... pairs) {
        if (!Msg.on(key)) return;
        Component c = Msg.text(key, pairs);
        for (UUID m : t.members.keySet()) {
            ServerPlayer p = online(m);
            if (p != null && t.can(m, perm)) p.sendSystemMessage(c);
        }
    }
}
