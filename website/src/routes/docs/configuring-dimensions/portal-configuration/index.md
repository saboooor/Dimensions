---
title: Portal configuration
date_created: 08-08-2022
last_updated: 12-28-2026
description: Choose materials, frame limits, destinations and exit behavior for a portal
---

# Portal configuration

Put one YAML file per portal type in `plugins/Dimensions/Portals/`. The filename `garden.yml` gives the portal ID `garden`. You can edit a copy in the [portal editor](/editor/).

## Example

This example uses a glowstone frame, water inside and a water bucket to ignite it. Replace `world_aether` with the name of a loaded world.

```yaml
configVersion: 4.0.0
Enable: true
DisplayName: Garden
Portal:
  Frame:
    Material: GLOWSTONE
    Face: all
  InsideMaterial: WATER
  LighterMaterial: WATER_BUCKET
  MinimumWidth: 4
  MinimumHeight: 5
  MaximumWidth: 14
  MaximumHeight: 15
World:
  Name: world_aether
Options:
  AllowedWorlds: [world]
  TeleportDelay: 4
  ExitPortal:
    Enable: true
    FixedWidth: -1
    FixedHeight: -1
```

## Identity and activation

Set `Enable: false` and run [`/dim reload`](/docs/general-info/commands/#reload-portal-definitions) to disable a portal type. Existing locations, links and tags stay in the save file. Set `Enable: true` and reload to restore portals whose frames are still intact.

`DisplayName` is the name shown to players. Changing it keeps the ID. The plugin uses `configVersion` to migrate older settings.

Use `true` or `false` for switches and whole numbers for frame sizes, light levels and teleport delays. The plugin also accepts quoted values such as `"false"` and `"5"` from older files. A malformed switch or a fractional or overflowing integer can prevent the portal from loading. Check the reload report and the console for the file and setting to correct.

## Frame and materials

| Key | Plugin default | Meaning |
| --- | --- | --- |
| `Portal.Frame.Material` | `COBBLESTONE` | Block used to build the outer frame |
| `Portal.Frame.Face` | `all` | Orientation restriction on frame blocks |
| `Portal.InsideMaterial` | `NETHER_PORTAL` | Block shown in the opening |
| `Portal.LighterMaterial` | `FLINT_AND_STEEL` | Item used for ignition |
| `Portal.MinimumWidth` / `Portal.MaximumWidth` | 3 / 14 | Allowed outer widths in blocks |
| `Portal.MinimumHeight` / `Portal.MaximumHeight` | 4 / 15 | Allowed outer heights in blocks |

Use `all` for a plain frame. On blocks with an axis, such as logs, use `X`, `Y` or `Z` to require a particular orientation. A directional block must support the chosen face, such as `NORTH`. The loader skips incompatible combinations and reports them in the console.

Dimensions include both edges. Leave at least one block open inside the frame. The largest supported outer size is 128 blocks per side. Horizontal frames use the width limits for both sides.

## Destination and timing

`World.Name` names the destination world and defaults to `world`. `Options.AllowedWorlds` controls where players can ignite the entrance. Changing the list leaves existing entrances in place. Omit it or use an empty list to allow all source worlds. A single name such as `AllowedWorlds: 'My World'` restricts ignition to that exact world. Names are case-sensitive. Quote names such as `'on'` and `'123'` so YAML reads them as text. Dimensions skips a definition with invalid entries, including blank names, extra whitespace around names or non-text values.

To exclude individual worlds, include `all` and prefix each excluded name with `!`. Quote the exclusions in YAML.

```yaml
Options:
  AllowedWorlds:
    - all
    - '!world_the_end'
    - '!world_nether'
```

`Options.TeleportDelay` is the normal wait in seconds. The default is 4. Use 0 for immediate travel. Creative and spectator players skip the delay.

## Exit portals

`Options.ExitPortal.Enable` defaults to `true`. Set it to `false` to prevent automatic exit construction. Older files use `Options.BuildExitPortal`. The current setting takes precedence during migration.

`Options.ExitPortal.FixedWidth` and `Options.ExitPortal.FixedHeight` default to `-1` to match the incoming frame. A fixed value measures the distance between the corner blocks. Add one to get the outer size. For example, a fixed width of 3 and height of 4 create a 4 × 5 frame. Use whole numbers from 2 to 127, or `-1` for an inherited dimension.

The resulting frame must fit the configured minimum and maximum sizes. Horizontal exits use a fixed width on both axes. With the default width of `-1`, a rectangular horizontal exit keeps both incoming lengths.

## Appearance

- `Portal.InsideSprite` accepts an optional MiniMessage sprite. `Portal.InsideSpriteOpacity` ranges from 0 to 1 and defaults to 1.
- `Options.LightLevel` ranges from 0 to 15. Zero disables the light.
- `Options.EnableParticles` defaults to `true`. `Portal.ParticlesColor` uses red, green and blue values from 0 to 255, such as `92;196;253`.
- `Portal.BreakEffect` selects the break sound and defaults to `BLOCK_GLASS_BREAK`.

## Entity rules

Merge these keys into your existing `Options` and `Entities` sections to let mobs travel, transform cows into pigs and occasionally spawn a mob at the entrance.

```yaml
Options:
  EnableEntitiesTeleport: true
  EnableMobsTeleport: true
Entities:
  Transformation:
    - "COW -> PIG"
  Spawning:
    Delay: 30s
    List:
      - "ZOMBIE;10"
      - "SKELETON;20"
```

Each spawn attempt rolls the entries in file order and stops at the first success. In this example, zombies have a 10% chance. Skeletons get a 20% roll only when the zombie roll fails, giving an overall 18% chance. Percentages must be whole numbers from 0 to 100. For repeated entity types, the last value wins and the first position is kept.

Use Bukkit entity names, with or without the `minecraft:` prefix. A replacement or spawn target must be spawnable. Players cannot be transformed. On Folia, a transformation requires the same region to own the original entity and destination. If the replacement cannot be created safely, the original stays in place.

Invalid entries prevent that portal definition from loading. Check the file and entry number in the server log.

## Entities.Spawning.Delay

Use a single delay or a range. Bare numbers keep their original millisecond meaning.
The suffixes `ms`, `s` and `t` specify milliseconds, seconds and server ticks.

- `5000`, `5000ms`, `5s` and `100t` all schedule a five-second delay at 20 ticks per second.
- `5s-10s` and `5-10s` both set a range from five to ten seconds.
- `0` disables the spawn task, even when `Entities.Spawning.List` has entries.

The plugin chooses the initial delay and repeating period from the configured range
when it starts the task. Positive delays shorter than one tick use one tick.
