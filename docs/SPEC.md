# Elements: Teams — Spec

Teams mod in the Elements family (TAC5 Studios / Telmarine). NeoForge 1.21.1, server-side, vanilla clients (chest-menu GUIs, no client mod required).
Mod id `elements_teams`, package `com.tac5studios.elementsteams`, config folder `config/elements_teams/`.
Decisions are added one topic at a time; sections marked **(open)** are still to be decided.

Guiding rules:
- Stand-alone: works with no other mod installed. Every hook is optional and only turns on when the other mod is present.
- Never uses vanilla scoreboard teams (a player can only be in one, and rank/tab mods already use them).
- Every feature has an on/off switch in `features.toml`; every other setting reloads with `/teams reload`.

---

## 1. Core (decided)
- Create, invite, join, leave, kick, disband, transfer ownership.
- Ranks: **Leader, Officer, Member** by default. The leader can rename ranks, add ranks and set each rank's permissions.
- Allies: two teams that agree to ally. Allies get no-friendly-fire and ally chat (both switches).
- Team chat: `/tc <message>` sends one message; `/tc` alone toggles team chat on/off.
- Friendly fire off between team members, including their tamed animals (switch).
- Team tag: short tag + color shown in chat and above the name (see section 4 for how it's shown).
- Invites work for online players only, expire after `invites.expire_seconds` (default 120).
- Join modes: invite only (default) or open (anyone can `/team join`).

## 2. Rank permissions (decided — per rank, set by the leader)
Invite · Claim for Team (when Claims is installed) · Kick (lower ranks only) · Promote / Demote (lower ranks only) · Manage Allies · Set Tag / Color · Use Team Bank (deposit) · Withdraw Team Bank · Set Team Home (when on) · Use Team Home (when on).
Leader is fixed at the top and has every permission.

## 3. Optional features (decided — switches, off by default)
- **Team home / warps / teleport** — `/team home`, `/team sethome`, `/team warp`. Off by default (servers that limit travel leave it off).
- **Levels** — team level raises the member cap and warp count; level-up by score or by bank balance (owner's choice).
- **Score** — points for kills, lost on death; `/team top` leaderboard; admin command to add/remove score for other plugins/datapacks.
- **Team bank** — needs an economy (see 5.4).

## 4. Tag display (decided)
- With Elements: Nexus: Nexus shows `{team}` in its chat format and tab list. Teams adds nothing to chat itself.
- Without Nexus: Teams can add the tag in front of chat messages itself (`[display] chat_tag` switch, on by default). Name-tag display above heads only through Nexus (no scoreboard teams).
- Tag rules: `tag.max_length` (default 4), letters/numbers only, blocked words list in `settings.toml`.

## 5. Integrations (decided)
All hooks by reflection or a public API — nothing required at runtime.

### 5.1 Elements: Claims
- Team-owned claims: a property owned by the team; removed on disband (section 8).
- Team claim allowance is separate from every member's personal allowance — the leader's (or anyone's) personal chunks are never used.
  - `settings.toml` `[claims] chunks_per_member` (default 100) × current member count. Owner/dev adjustable; `max_team_chunks` optional hard cap (0 = no cap).
  - Members joining/leaving change the allowance. A member leaving never removes or shrinks claims already made; if the team now has more chunks than its allowance, new team claims are refused until enough members join for the allowance to cover the claimed chunks again.
- When a player on a team with more than one member claims a chunk (Claim Deed, command or map), Claims asks first: **Team claim** or **Personal claim** (clickable chat choice; the map shows the same two buttons). Solo team = personal claim, no question.
  - Personal: goes to the player's active property and their personal allowance, as normal.
  - Team: goes to the team claim (made on the first team chunk) and counts only against the team allowance.
- Rank permission **Claim for Team** decides who gets the Team choice; without it the claim is personal and no question is asked.
- A claim owner can add a **team** to a claim and pick the rank its members get (same rank list as Claims).
- Team members join/leave that rank automatically when they join/leave the team.
- Needs a Claims update to read `TeamsAPI`.

### 5.2 Elements: Nexus
- `{team}` placeholder for chat format, tab list and side panel.
- Team chat and ally chat go through Nexus's chat formatting and Discord bridge rules (team chat never goes to Discord).
- Needs a Nexus update to read `TeamsAPI`.

### 5.3 Codex: Cartography
- Teammates shown on the minimap and world map (and allies, switch).
- Cartography's server side reads `TeamsAPI` and sends positions over its own map channel; only teammates get each other's positions.
- Needs a Cartography update.

### 5.4 Elements: Vault
- Team bank as a Vault account owned by the team.
- Works with any economy mod that uses Vault.
- Uses Vault's named accounts (`Account(teamId, "team_bank", currency)`, `supportsAccounts`, `createAccount`, `deposit/withdraw/transfer(Account …)`, `deleteAccount`). Member deposits = `transfer(player default account → team account)`.
- Needs the economy mod to support named accounts (Elements: Economy update). When the currency doesn't support them, the team bank is off for that currency.

### 5.5 Other team mods (overlap guard)
- FTB Teams (`ftbteams`), Open Parties and Claims (`openpartiesandclaims`), Argonauts (`argonauts`): when one is installed, Teams stays inactive unless `force_on` is set in `features.toml` (same as Claims).
- Extra mod ids in `overlap_guard.mods`.

### 5.6 Importers
- `/teams import ftb|opac|argonauts` — reads the other mod's saved data (members, ranks, allies, names) into Teams. Run once with the other mod removed.

### 5.7 Public API
- `TeamsAPI`: team of a player, members, rank, allies, `isAlly(a, b)`, `isTeammate(a, b)`, team tag/color, events for join/leave/disband.
- Published the same way as Vault (CurseMaven) so other mods can compile against it.
- Class `com.tac5studios.elementsteams.api.TeamsAPI`, static methods with plain Java types only (Claims and Nexus reach it by reflection):
  - `boolean active()` · `UUID teamOf(UUID player)` (null = no team) · `String name(UUID team)` · `UUID leader(UUID team)` (null = team gone) · `int size(UUID team)` · `boolean isMember(UUID team, UUID player)`
  - `boolean can(UUID player, String permission)` (team rank permissions, e.g. `claim_for_team`) · `int claimAllowance(UUID team)` (chunks_per_member × members, capped by max_team_chunks)
  - `UUID teamByName(String name)` · `List<String> teamNames()` · `void onDisband(Consumer<UUID> team)`
  - Nexus: `String tag(UUID player)` (colored tag, "" when none) · `String chatChannel(UUID player)` ("team", "ally" or "") · `List<UUID> recipients(UUID player, String channel)`
- Rank permission id for Claim for Team: `claim_for_team`.

## 6. Menu (decided)
`/team` opens a chest menu: Members (heads, promote/demote/kick), Ranks (permissions, names, order), Allies, Settings (tag, color, join mode, friendly fire), and Home/Bank pages when those features are on.

## 7. Commands, permissions, config (decided, defaults open)
| Command | Permission | Default |
|---|---|---|
| `/team` (menu) | `teams.use` | everyone |
| `/team create <name> [tag]` | `teams.create` | everyone |
| `/team invite <player>` / `join` / `leave` / `kick` / `disband` | `teams.use` | everyone |
| `/team ally <team>` / `unally` | `teams.use` | everyone |
| `/team transfer <player>` | `teams.use` | everyone |
| `/tc [message]`, `/ac [message]` | `teams.chat` | everyone |
| `/team home` / `sethome` / `warp` | `teams.home` | everyone (feature off by default) |
| `/team top` | `teams.top` | everyone |
| `/teams admin disband|rename|setleader|score <team>` | `teams.admin` | OP 2 |
| `/teams import <ftb\|opac\|argonauts>` | `teams.admin` | OP 2 |
| `/teams reload` | `teams.reload` | OP 2 |

- Team size: `teams.size` node value (any permission mod), fallback `settings.toml` `[teams] max_members` (default 10).
- Max allies: `max_allies` (default 3).
- Files: `features.toml` (switches + overlap guard), `settings.toml`, `messages.toml`, data in `world/elements_teams/teams.json` with rotating backups.
- All nodes registered at startup.

## 8. Defaults and disband rules (decided)
- Team size default 10 (`max_members`), max allies default 3 (`max_allies`).
- Allies see each other on the map by default (`[cartography] show_allies = true`).
- Leader leaves without transferring: leadership passes to the next highest rank (ties → the member who has been in the team longest). Last member leaving disbands the team.
- Disband — claims: team-owned claims revert to wilderness (removed). Player-owned claims that only had the team added just drop the team.
- Disband — bank: every deposit and withdrawal is recorded (player, amount, time) in `world/elements_teams/bank/<team>.json`.
  - Each depositor's net amount = their deposits minus their withdrawals.
  - Bank holds at least the total of net amounts: each depositor gets their net amount back (offline players paid on next join if the economy needs them online); anything left over is split evenly between the members.
  - Bank holds less than the total: the whole balance is split evenly between the members.
  - Payouts logged to the console and the team record.

## 9. Build phases
1. Core: teams, ranks, invites, chat, friendly fire, menu, storage, commands, MCF, overlap guard, reload.
2. TeamsAPI + Nexus `{team}` + Claims team trust.
3. Cartography teammates + Vault team bank.
4. Optional features: home/warps, levels, score.
5. Importers.

## 10. References
Ideas only, no code copied: BetterTeams (MIT), Argonauts (MIT), Party System (MIT), Parties. FTB Teams is All Rights Reserved — nothing taken from it.
