# Elements: Teams

Teams for NeoForge 1.21.1 and up. Players create a team, invite friends, set up ranks, talk in team chat, ally with other teams and share a team bank. Server-side only; players don't install anything.

## Versions

Every jar has the same features, configs and commands. Grab the one for your Minecraft version.

| Minecraft | Jar |
| --- | --- |
| 1.21.1 | `elements_teams-<version>.jar` |
| 1.21.3 - 1.21.10 | `elements_teams-<version>-1.21.3-10.jar` |
| 1.21.11 | `elements_teams-<version>-1.21.11.jar` |
| 26.1.x | `elements_teams-<version>-26.1.jar` |
| 26.2.x | `elements_teams-<version>-26.2.jar` |
| 26.3.x | `elements_teams-<version>-26.3.jar` |

Hooks into other mods only work on the versions those mods are made for.

## Features

- **Teams:** create, invite, join, leave, kick, transfer leadership and disband. Invites are for online players and run out after a while. Teams can be invite only or open to anyone.
- **Ranks:** every team starts with Leader, Officer and Member. The leader can rename ranks, add new ones, change their order and pick what each rank may do: invite, claim for the team, kick, promote and demote, manage allies, set the tag and color, and use or withdraw from the team bank.
- **Leadership:** when the leader leaves, the next highest rank takes over (the longest member wins a tie). The last member leaving disbands the team.
- **Team chat:** `/tc <message>` talks to your team, `/ac <message>` to your team and allies. `/tc` or `/ac` on their own switch all your chat to that channel until you switch back.
- **Allies:** two teams ally when both ask. Allies can't hurt each other and share ally chat.
- **Friendly fire:** members can't hurt each other or each other's tamed animals. A team leader can turn it back on for their team.
- **Team tag:** a short colored tag shown in front of names in chat.
- **Team bank:** needs Elements: Vault and an economy that supports named accounts. Every deposit and withdrawal is recorded. When a team disbands, each player gets back what they put in (minus what they took out) and anything left is split evenly between the members. If the bank holds less than that, the whole balance is split evenly instead. Players who are offline get paid when they next join.
- **Team chest:** one shared chest per team, `/team chest` or from the menu. Rank permission decides who can open it. When a team disbands, the leader gets what's inside.
- **Team glow:** teammates see each other with a glowing outline. Only they see it. `/team glow` turns it off for yourself. Allies can glow too (switch).
- **Location ping:** `/team ping [note]` marks the block you're looking at for your team: a chat line with the spot and distance, a sound, and a particle beam only your team sees.
- **Message of the day:** `/team motd <text>` sets a message members see when they join.
- **Member notes:** ranks with the Member Notes permission can keep a note on each member (`/team note <player> <text>`), shown on the member's head in the menu.
- **Join requests:** players can ask to join invite-only teams (`/team request <team>`). Members who can invite get a clickable accept or deny line, and see waiting requests when they join. Requests run out after a set time.
- **Team list:** players without a team can browse every team in the menu, then join open teams or ask to join the rest.
- **Blocklist:** `/team block <player>` stops a player from asking to join, joining or being invited.
- **Leaderboard:** `/team top [stat] [page]` ranks teams by score, kills, deaths, K/D, mob kills, boss kills, members, level or bank.
- **Team home and warps (off by default):** `/team sethome` and `/team home`, plus named warps. A short wait before teleporting (moving or getting hurt cancels it) and a cooldown after. Rank permissions decide who can set them and who can use them.
- **Score (off by default):** PvP points for killing players outside your team and allies, lost when a member dies. Killing the same player again within a few minutes gives nothing.
- **Levels (off by default):** a team levels up by score. Each level can add member slots and warps. The level table is in settings.toml.
- **Team buffs (off by default):** potion effects members get once their team reaches a level, set in settings.toml. They can be limited to members with enough teammates nearby.
- **Discord webhook (off by default):** posts team events to a Discord channel: teams created and disbanded, alliances, level ups, and joins and leaves if wanted. settings.toml takes the webhook's ID and token (the two parts after `/webhooks/` in its URL); it only ever posts to Discord.
- **Auto-disband (off by default):** disbands teams whose members have all been offline for a set number of days. It works like a normal disband (bank refunds, chest to the leader). Teams can be listed as exempt.
- **Import:** `/teams import ftb|opac|argonauts` brings teams over from FTB Teams, Open Parties and Claims or Argonauts: names, members, ranks, allies, color, and the guild headquarters as the team home. Remove the other mod first; its saved files stay in the world folder and are read from there. It shows what it found first, then `confirm` brings them in. Players already in a team are left alone.
- **Menu:** `/team` opens a chest menu for members, join requests, ranks, allies, settings, the bank, the chest, home and warps, and the team level. Players without a team can create one, accept invites, join open teams or browse every team from it.

Teams never uses vanilla scoreboard teams. It takes over the `/team` command; vanilla's `/team` (scoreboard teams) moves to `/teams scoreboard` with the same subcommands, OP 2 as before. Datapacks or command blocks that use `/team` need the new name.

## Hooks

- Hooks into Elements: Claims (team claims with their own chunk allowance, based on the number of members).
- Hooks into Elements: Nexus (`{team}` in chat, the tab list and nametags; team and ally chat go through its chat filter and mutes).
- Hooks into Elements: Vault (team bank).
- Hooks into Odyssey Quests (team quests: members share quest progress, except quests set to individual progress; a player who joins a team gets the team's progress).

Other mods can read teams (and add score) through `com.tac5studios.elementsteams.api.TeamsAPI`. It only uses plain Java types, so it can be called by reflection.

If FTB Teams, Open Parties and Claims or Argonauts is installed, Teams stays inactive so players aren't in two team systems at once. `force_on` in features.toml overrides that. To move over, remove the other mod, restart and run `/teams import`.

## Commands

| Command | Permission | Default |
|---|---|---|
| `/team` | `teams.use` | everyone |
| `/team create <name> [tag]` | `teams.create` | everyone |
| `/team invite <player>` | `teams.use` | everyone |
| `/team join <team>` | `teams.use` | everyone |
| `/team leave` | `teams.use` | everyone |
| `/team kick <player>` | `teams.use` | everyone |
| `/team promote <player>` / `demote <player>` | `teams.use` | everyone |
| `/team transfer <player>` | `teams.use` | everyone |
| `/team disband` | `teams.use` | everyone |
| `/team ally <team>` / `unally <team>` | `teams.use` | everyone |
| `/team info [team]`, `/team list` | `teams.use` | everyone |
| `/team tag <tag>`, `/team color <code>`, `/team rename <name>` | `teams.use` | everyone |
| `/team joinmode <open\|invite>`, `/team friendlyfire <on\|off>` | `teams.use` | everyone |
| `/team bank`, `/team bank deposit <amount>`, `/team bank withdraw <amount>` | `teams.use` | everyone |
| `/tc [message]`, `/ac [message]` | `teams.chat` | everyone |
| `/team home`, `/team sethome`, `/team delhome` | `teams.home` | everyone |
| `/team warp <name>`, `/team setwarp <name>`, `/team delwarp <name>`, `/team warps` | `teams.home` | everyone |
| `/team chest` | `teams.use` | everyone |
| `/team glow` | `teams.use` | everyone |
| `/team ping [note]` | `teams.use` | everyone |
| `/team motd [text\|clear]` | `teams.use` | everyone |
| `/team note <player> [text\|clear]` | `teams.use` | everyone |
| `/team request <team>` | `teams.use` | everyone |
| `/team requests`, `/team requests accept\|deny <player>` | `teams.use` | everyone |
| `/team block <player>`, `/team unblock <player>`, `/team blocklist` | `teams.use` | everyone |
| `/team level [team]` | `teams.use` | everyone |
| `/team top [stat] [page]` | `teams.top` | everyone |
| `/teams admin score <team> add\|remove\|set <amount>` | `teams.admin` | OP 2 |
| `/teams import <ftb\|opac\|argonauts> [confirm]` | `teams.admin` | OP 2 |
| `/teams admin disband\|rename\|setleader\|info <team>` | `teams.admin` | OP 2 |
| `/teams reload` | `teams.reload` | OP 2 |
| `/teams scoreboard ...` (vanilla `/team`) | OP 2 | OP 2 |

What a player can do inside their team is decided by their team rank, not by permission nodes.

Team size can be set per leader with the number node `teams.size` (for example `teams.size=15`). Without it, `max_members` in settings.toml is used.

## Config

All in `config/elements_teams/`:

- `features.toml`: on/off switches and the overlap guard. Switches marked (restart) need a restart.
- `settings.toml`: team size, allies, invite time, name and tag rules, colors, default ranks, team claim allowance, bank currency, home and warps, score points, the leaderboard, the level table, chest size, glow range, ping, join requests, the Discord webhook, buffs, auto-disband, saving.
- `messages.toml`: every message players see.

`/teams reload` reloads settings.toml and messages.toml.

Team data is saved in `world/elements_teams/teams.json`, with a copy in `backups/` at every start. Bank records are in `world/elements_teams/bank/`, team chests in `world/elements_teams/chests/`.

## Building

All jars land in `build/libs/`.

- 1.21.1: `gradlew build` (Java 21)
- 1.21.3 and up: `gradlew -p versions assemble` (the 26.x jars need JDK 25; Gradle downloads it if it's missing)

The 1.21.1 code is in `src/`. The newer versions share the code in `versions/common`; the calls that differ per version are in `versions/v3`, `v5`, `v9`, `v11` and `v26`, and the rename lists for 1.21.11 and 26.x are in `versions/common11` and `versions/mc26_*`.

## License

Free to use in any modpack or on any server. Credit Telmarine, no resale. See LICENSE.
