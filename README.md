# SimpleTPA

SimpleTPA is a server-side Fabric and NeoForge mod for Minecraft 26.3 that adds a player-to-player teleport request system.

## Features

- Requests expire after 60 seconds, accepting a request teleports the requester to the accepting player's position and denying it expires the request immediately
- A request stays open, and an auto-accept waits for `/tpaccept`, while the accepting player is dead, in spectator mode, in the air by flight or with an elytra (unless the requester can fly, for example in creative mode), or watching the End credits
- A request also stays open while the requester is dead or watching the End credits
- A request waits while the requester could not arrive safely at the accepting player's position: inside blocks, in or on a block the game counts as dangerous for players (fire, lava, lava cauldrons, magma, lit campfires, cactus, sweet berry bushes, wither roses, powder snow), outside the world border, and in the air above a drop that would hurt them
- A player riding or standing on something you can stand on, such as a happy ghast with a harness, gives you a landing spot, so their request goes through, and the drop below the spot is what decides: a drop shorter than the game's safe fall distance (three blocks by default) is fine, so a player sneaking at the edge of a block over a short drop is still reachable
- A drop into water or powder snow, or through a cobweb, ladder, vines or another block the game counts as resetting a fall, does not hurt, but a fall that goes on below such a block counts again from its bottom
- The part of a fall that the requester's Slow Falling lasts through does not hurt either. When the effect runs out on the way down, the check does not allow for network delay: the game can count up to about half a block more fall per tick (50 ms) of round trip, so a requester with a high ping may take some fall damage the check did not expect
- All of these landing checks, and the flight check, are skipped for a creative or spectator requester
- Every player chooses for themselves whether the drop check holds their requests (`/tpasafety`), it is on for everyone to begin with, and with it off a request goes through and the requester falls
- The player who sent or accepted the request is told why it waited
- Each player keeps an "auto-accept" whitelist of players who may teleport to them without their request being accepted, edited with `/tpautoaccept` and controlled by the `simpletpa:auto_accept` gamerule (enabled by default)

## Requirements

- Minecraft 26.3
- Java 25+
- [Fabric Loader](https://fabricmc.net/use/) 0.19.5+ with [Fabric API](https://modrinth.com/mod/fabric-api) ([download the latest release](https://modrinth.com/mod/fabric-api/versions)), or [NeoForge](https://neoforged.net/) 26.3.0.99+
- [BrainageLib](https://github.com/brainage04/BrainageLib) 2.0.0+ and below 3.0.0 ([download the latest release](https://github.com/brainage04/BrainageLib/releases/latest))

## Commands

- `/simpletpa help` - prints this list
- `/tpa <player>`, `/tprequest <player>` - request to teleport to a player
- `/tpaccept [<player>]` or `/tpdeny [<player>]` - accept or deny a pending request from a player, by name or UUID (`[<player>]` can be left out if only one request is pending)
- `/tpautoaccept list` - prints your "auto-accept" whitelist of players who can automatically teleport to you without their requests having to be accepted. A name that two entries share is followed by each player's UUID
- `/tpautoaccept add <player>` - allow a specific player to teleport to you immediately (if `simpletpa:auto_accept` is `true`)
- `/tpautoaccept remove <player>` - remove a player from your "auto-accept" whitelist, whether they are online or not. `<player>` is an online player's name, a name from `/tpautoaccept list` or the player's UUID. A name that two offline entries share removes neither of them, so remove them by UUID
- `/tpautoaccept clear`
- `/tpautoaccept [*]` - auto-accept requests from everyone (if `simpletpa:auto_accept` is `true`). Run it twice within 30 seconds to turn it on, and again to turn it off
- `/tpauto` - short for `/tpautoaccept`, with all the same subcommands
- `/tpasafety [on | off]` - `on` makes your requests wait while the player you teleport to is in the air above a long drop and tells you why, `off` lets them through so you fall when you arrive, and without an argument it prints which one is set
- `/gamerule simpletpa:auto_accept true | false` - when `true`, a player can teleport to another player instantly if that player has them on their "auto-accept" whitelist

SimpleTPA also uses BrainageLib's `/servermods` commands, listed in [BrainageLib's README](https://github.com/brainage04/BrainageLib#commands).

## Configuration

The `simpletpa:auto_accept` gamerule (default `true`) is described under Commands. SimpleTPA 1.1.0 and earlier called it `simpletpa:allow_instant_tpa_accepting`. A world that set the old name keeps its value the first time it starts with a later version.

Each player's choice of the drop check is kept in `simpletpa-safety.json` in the world folder, and each player's auto-accept whitelist in `simpletpa-instant-accept-whitelist.json`. A file the mod cannot read is left as it is, and the choices apply until the server stops.

## Documentation

- [Release automation](docs/RELEASE.md)
- [Modrinth publishing](docs/MODRINTH.md)
