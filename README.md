# SimpleTPA

SimpleTPA is a server-side Fabric and NeoForge mod for Minecraft 26.4.1 that adds a player-to-player teleport request system.

## Features

- Requests expire after 60 seconds, and denying one expires it at once
- Accepting a request teleports the requester to the accepting player's position
- If the accepting player is riding something with a free seat, such as a boat or a happy ghast, the requester gets that seat. If it is full, the requester lands on top of a happy ghast, or beside any other vehicle, and the request waits while there is no ground beside it
- A request stays open, and an auto-accept waits for `/tpaccept`, while the accepting player is dead, watching the End credits, in spectator mode or in the air by flight or elytra (unless the requester can fly), and an auto-accept from a requester who is dead or watching the End credits fails with a message and queues nothing
- A request waits while the requester could not land safely: inside blocks, in or on dangerous blocks (fire, lava, lava cauldrons, magma, lit campfires, cactus, sweet berry bushes, wither roses, powder snow), outside the world border, or above a drop that would hurt
- A free seat is safe at any height. A player standing on something solid, such as a happy ghast, is a landing spot, and otherwise only the drop below decides: shorter than the safe fall distance (three blocks by default) is fine, so a player sneaking at a block's edge over a short drop is reachable
- Drops into water, or through cobwebs, ladders, vines and other blocks that reset a fall, do not hurt, and a fall below such a block counts again from its bottom
- Slow Falling covers the part of a fall it lasts through, but the check ignores network delay, so a requester with a high ping may take some fall damage when it runs out mid-fall
- Landing and flight checks are skipped for a creative or spectator requester
- `/tpasafety` turns the drop check on or off for yourself (on by default), and off lets the request through so the requester falls
- The player sending or accepting a request is told why it waits
- **Long drops**: if an automatic teleport would hurt you, repeat `/tpa <player>` within 30 seconds to go anyway. This does not override other hazards
- Each player has an "auto-accept" whitelist (`/tpautoaccept`) of players who may teleport to them without acceptance, switched on or off server-wide by `auto_accept` in the config (enabled by default)

## Requirements

- Minecraft 26.4.1
- Java 25+
- [Fabric Loader](https://fabricmc.net/use/) 0.20.0+ with [Fabric API](https://modrinth.com/mod/fabric-api) ([download the latest release](https://modrinth.com/mod/fabric-api/versions)), or [NeoForge](https://neoforged.net/) 26.4.0.0-beta+
- [BrainageLib](https://github.com/brainage04/BrainageLib) 1.0.0+ and below 2.0.0 ([download the latest release](https://github.com/brainage04/BrainageLib/releases/latest))

## Commands

- `/simpletpa help` - prints this list
- `/tpa <player>`, `/tprequest <player>` - request to teleport to a player
- `/tpaccept [<player>]` or `/tpdeny [<player>]` - accept or deny a pending request from a player, by name or UUID (without `[<player>]` it answers the only pending request, or lists several with a button for each)
- `/tpautoaccept list` - prints your "auto-accept" whitelist of players who can automatically teleport to you without their requests having to be accepted. A name that two entries share is followed by each player's UUID
- `/tpautoaccept add <player>` - allow a specific player to teleport to you immediately (if `auto_accept` is enabled in the config)
- `/tpautoaccept remove <player>` - remove a player from your "auto-accept" whitelist, whether they are online or not. `<player>` is an online player's name, a name from `/tpautoaccept list` or the player's UUID. A name that two offline entries share removes neither of them, so remove them by UUID
- `/tpautoaccept clear` - clear your "auto-accept" whitelist
- `/tpautoaccept [*]` - auto-accept requests from everyone (if `auto_accept` is enabled in the config). Run it twice within 30 seconds to turn it on, and again to turn it off
- `/tpauto` - short for `/tpautoaccept`, with all the same subcommands
- `/tpasafety [on | off]` - `on` makes your requests wait while the player you teleport to is in the air above a long drop and tells you why, `off` lets them through so you fall when you arrive, and without an argument it prints which one is set
- `/simpletpa config [status]` - shows every setting
- `/simpletpa config <auto_accept|landing_checks|reset_fall> [status|enable|disable|toggle]` - shows or changes a setting and saves the change
- `/simpletpa config reload` - re-reads all three config files and reports each result

The `config` commands are for operators (level 2 or higher), and for you in your own single-player world, even with cheats off. Command blocks and functions cannot use them.

SimpleTPA also uses the `/brainagelib` commands of [BrainageLib](https://github.com/brainage04/BrainageLib#commands).

## Config

Server settings in `config/simpletpa.json` apply to every world and default to on. Each player's drop check choice is in `config/simpletpa-safety.json` and their auto-accept whitelist in `config/simpletpa-instant-accept-whitelist.json`.

- **Auto Accept** (`auto_accept`): whether whitelisted and accept-all requesters teleport instantly
- **Landing Checks** (`landing_checks`): blocks unsafe arrivals, including flight and the void. Even with checks off, dead players, spectators and players watching the End credits cannot accept
- **Reset Fall** (`reset_fall`): a successful teleport clears your previous fall and any fall protection from an impulse, like an ender pearl. With it off, you keep the fall and the drop check counts that distance too

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
