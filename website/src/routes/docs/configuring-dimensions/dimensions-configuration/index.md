---
title: Dimensions configuration
date_created: 08-07-2022
last_updated: 12-28-2026
description: Server defaults for portal searches, lighting, activation, entity travel and diagnostics
---

# Dimensions configuration

Edit `plugins/Dimensions/config.yml` for server-wide settings. Use [portal files](/docs/configuring-dimensions/portal-configuration/) for individual portal types. Back up the file and run [`/dim reload`](/docs/general-info/commands/#reload-portal-definitions) to apply changes. Check the console for values that fell back to defaults.

Use YAML booleans and whole numbers without quotes in this file. Leave `configVersion` to the plugin.

## Find an existing exit

Dimensions searches for the same portal type in the destination world. The search compares horizontal distance from the scaled target.

| Setting | Default | Effect |
| --- | --- | --- |
| `searchRadius` | `128` | Search distance in blocks, multiplied by the destination-to-source size ratio. |
| `searchFirstClonePortal` | `true` | Try a matching axis and size first, then apply the next two filters if no match was found. |
| `searchSameAxis` | `false` | Require a matching orientation in the regular search. |
| `searchSameSize` | `false` | Require matching frame dimensions in the regular search. |
| `ignoreLinkedPortals` | `false` | Exclude entrances that already have a link from the search. |

## Build a new exit

If the portal type allows automatic exit construction, Dimensions checks the frame, landing space, other active portals and the border before placing blocks.

- `safeSpotSearchRadius` defaults to `16`. The search starts at the target and expands outwards. Set it to `0` to check only the original position. Larger searches can increase work on the destination region.
- `safeSpotSearchAllY` defaults to `true`. With a positive radius, upright portals can check the full allowed height range on the final pass. Horizontal portals use the local search.
- `fallbackWorld` defaults to the first loaded world. It can supply a return world when the configured destination is the entrance’s own world and no previous linked world is known. An unknown fallback name produces a warning and uses the first world.

See [world settings](/docs/general-info/worlds-dimensions/#control-exit-coordinates) for `Worlds`, `MinHeight`, `MaxHeight` and `Size`.

## Activation and display

| Setting | Default | Effect |
| --- | --- | --- |
| `showPortalsToPlayers` | `true` | Players using `/dim` or `/dim info` can see the portal menu. When off, the command reports the plugin version. |
| `consumeItems` | `true` | Successful player ignition outside Creative uses one item, empties the bucket or applies a point of wear to a breakable tool. |
| `enableNetherPortalEffect` | `true` | Show the Nether portal effect when a player enters. |
| `enablePortalLighting` | `true` | Allow light blocks for portal types with a positive `Options.LightLevel`. |
| `portalInsideDelay` | `1` | Ticks before redrawing the inside for a viewer, with a minimum of one tick. |
| `enableEntitiesTeleport` | `false` | Default for non-player travel. A portal type can override it and exclude mobs separately. |
| `updateEveryTick` | `7` | Positive interval in ticks for nearby entity checks at entrances that allow non-player travel. |

## Diagnostics

`debugLevel` defaults to `2`. The console includes messages at or below that level, from `0` for very high priority through `5` for debug output. `enableDebugLogging` defaults to `false` and controls extra event diagnostics. Turn it off again when finished troubleshooting.

`listenToEvents` defaults to the full list of portal destruction causes. Keep the generated list unless you deliberately want to stop checking particular causes. Removing an entry can leave a damaged portal active.
