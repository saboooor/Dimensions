---
title: Worlds and dimensions
date_created: 09-13-2022
last_updated: 12-28-2026
description: Choose a loaded world, generate a destination and control how exit coordinates scale
---

# Worlds and dimensions

## Use a loaded world

Set **Target Dimension** under [Settings](/editor/?tab=settings) to the exact name of a world your server has loaded. For a world named `garden`, the portal file contains this section.

```yaml
World:
  Name: garden
```

An existing world folder still needs to be loaded. Import or load it with your server’s world manager before enabling the portal. Run `/dim reload` after the world is available so Dimensions can apply its world settings. A missing destination can prevent travel.

[Allowed source worlds](/docs/portal-creator/extra-options/#allowed-source-worlds) control where players can ignite an entrance. Set those separately from the destination.

## Create a destination with Custom Worlds

Install `CustomWorlds-4.0.0.jar` in `plugins/Dimensions/Addons/`, restart and use `/dim addons` to check for `DimensionsCustomWorldsAddon`. Use a fresh world name for a test. Add these sections to a portal definition, merging them into any existing `World` and `Addon` sections.

```yaml
World:
  Name: sky_test
Addon:
  WorldGenerator:
    Name: VOID
    Environment: NORMAL
    Seed: '9223372036854775807'
    SpawnPlatform: true
```

**World creation happens when the enabled portal type is registered**, including at startup and on `/dim reload`. Check the destination and seed before setting `Enable: true`. Use a single world name without leading or trailing spaces. Quote names such as `"2026"` or `"on"` so YAML keeps them as text. A disabled portal leaves the world alone. The add-on reuses a loaded world and leaves its generator unchanged.

- `DEFAULT` generates the add-on’s hills, caves and ores. `VOID` generates empty chunks without structures. Omit the generator or use `none` to leave loading to another plugin.
- `Environment` accepts `NORMAL`, `NETHER` or `THE_END` and defaults to `NORMAL`.
- Omit `Seed` for a server-selected seed. Use a signed 64-bit decimal integer for repeatable terrain. Quoting it preserves every digit through the editor.
- `SpawnPlatform` defaults to `false`. On a new VOID origin chunk, `true` adds a 3 × 3 bedrock floor under the world spawn near X 8 and Z 8. The pad stays at spawn. Prepare a safe landing at the actual portal destination too.

Changing a generator setting leaves existing chunks intact. Keep backups of any worlds you intend to reuse.

## Control exit coordinates

In `plugins/Dimensions/config.yml`, settings under `Worlds` describe loaded worlds. Use the exact names and run `/dim reload` after changes.

```yaml
fallbackWorld: world
Worlds:
  world:
    Size: 8000
  garden:
    MinHeight: 0
    MaxHeight: 128
    Size: 4000
```

The normal target uses the destination size divided by the source size. In this example, an entrance at X 400 and Z −120 in `world` starts its exit search near X 200 and Z −60 in `garden`. A fixed destination can override the target. The actual world border still limits travel. Setting `Size` changes the calculation and leaves the border in place. Omit it to use the world border size.

Height is scaled by the entrance’s relative position in its source height range. `MinHeight` is the inclusive lower bound and `MaxHeight` is the exclusive upper bound. The entire frame must fit within the destination’s usable height, with space below it. Omit the limits to use the world’s build range.

See [server configuration](/docs/configuring-dimensions/dimensions-configuration/) for existing links, exit searches and the fallback world.
