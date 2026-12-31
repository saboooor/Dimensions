# Portable Portals

Use `/dim spawnPortal -portal <id>` or `/dim build -portal <id>` to build a portal at the first non-air block in the target player's line of sight, up to five blocks away. If the player is looking into open air, the last block in range is used. The command requires `dimensions.command.spawnPortal`.

A public portal with no time or use limit stays open. Choose a limit to make it temporary. New portals keep their limits across reloads and restarts. Offline time counts toward expiry. Missed effects are skipped. If a required add-on is missing, the saved portal waits for a reload with that add-on available.

A successful local trip or an uncancelled command or proxy handoff counts toward
`-uses` and closes a private portal. A handoff counts immediately, without waiting
for the remote server. Cancelled uses and failed local teleports leave the portal
available.

The command checks the entrance and any supports it places for overlap with
active portals. Temporary portals restore only blocks that still match what
they placed. Later edits, blocks with stored data, and blocks now used by
another portal are left alone.

## Examples

- `/dim spawnPortal -portal aether -public false` creates a single-use portal for the player.
- `/dim build -portal aether -player Alex -uses 3` creates a portal with three uses at Alex's target block.
- `/dim spawnPortal -portal aether -time 60 -timeEffects 5000->timer1,30000->timer2` sets a one-minute lifetime and schedules effects after 5 and 30 seconds.

## Command options

Supply each option once, followed by its value. Portal IDs and player names are case sensitive where required by the server.

| Option | Meaning |
| --- | --- |
| `-portal <id>` | Required ID of an enabled portal type |
| `-player <name>` | Online player whose position and view determine placement. Required from the console |
| `-width <blocks>` | Full frame width, including both sides. Defaults to 4 |
| `-height <blocks>` | Full frame height, including top and bottom. Defaults to 5. Horizontal portals use width for both sides |
| `-public true\|false` | Defaults to true. False limits use to the target player and closes the portal after use |
| `-time <seconds>` | Lifetime in whole seconds. A positive value requires Timed Portals |
| `-timeEffects <ms->pack,...>` | Optional effects measured from creation. Requires a positive time. Use delays from 50 ms through the portal lifetime |
| `-uses <count>` | A positive limit requires Limited Uses |
| `-world <name>` | Choose a loaded destination world |
| `-location <x,y,z>` | Exit search coordinates, including negative or fractional values. Normal exit placement rules apply |

Frame dimensions must fit the selected portal type. Both limits default to zero, which leaves that limit disabled. Command options apply to the spawned instance.
