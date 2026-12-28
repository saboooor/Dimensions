---
title: Extra options
date_created: 07-26-2022
last_updated: 12-28-2026
description: Set the destination, lighter item, exit behavior and particles
---

# Extra options

## Settings

Open [Settings in the editor](/editor/?tab=settings) to configure a new portal.

- **Enable Portal on Server** controls whether the plugin activates this portal type. Both example files start disabled. Select **Disabled on server** in the preview to jump to this switch.
- **Target Dimension** takes the destination world name. Check the spelling against your server’s loaded worlds.
- **Lighter Item** takes a material name such as `FLINT_AND_STEEL` or `WATER_BUCKET`.
- **Teleport Delay (s)** sets how long a player normally waits inside the portal. Use zero for immediate travel.
- **Light level (0–15)** sets the light inside the frame. Zero turns it off. The server setting `enablePortalLighting` controls placement of light blocks. When you edit an older LightAPI setting, the editor writes `Options.LightLevel`.
- **Enable Particles** controls the portal’s built-in particle effect.
- **Auto-Build Exit Portal** controls whether Dimensions can build an exit frame at the destination.

### Non-player travel

Use **Server default** to follow `enableEntitiesTeleport` in the server configuration. **Block** restricts the entrance to players. **Allow** enables other entities such as dropped items. Switch off **Include mobs** to keep mobs out even when other non-player entities can travel.

These choices leave player travel and [entity spawning rules](/docs/configuring-dimensions/portal-configuration/#entity-rules) unchanged.

### Allowed source worlds

This list controls where players can ignite a portal. Leave it blank for every world or enter one exact world name per line. Names are case-sensitive. To allow all worlds except two, enter the following lines.

```text
all
!world_the_end
!world_nether
```

Exclusions take priority. A list that contains only exclusions blocks every source world. The editor warns you if no world is allowed.

### Exit size

Leave **Fixed exit width** and **Fixed exit height** off to match the entrance. Turn on either switch to choose an outer size in blocks, including both frame edges. Horizontal portals use the width for both sides and keep both original side lengths when the width is unfixed.

For a 4 × 5 exit, enter 4 and 5. The editor writes the corner distances `FixedWidth: 3` and `FixedHeight: 4` in YAML. If you change your entrance minimums and see a warning, choose a size in the displayed range or turn off the fixed dimension.

See the [portal configuration reference](/docs/configuring-dimensions/portal-configuration/) for frame limits and world restrictions.

## Particles

Open [Particles in the editor](/editor/?tab=particles) and add a preset or a layer. Hide layers you want to omit. Use **Pause preview** and **Step 1 tick** to pick a frame. The [Particles add-on guide](/docs/addons/premium-addons/particles-addon/#particles-editor) covers exporting and installing the linked pack.

Select a layer to position it relative to the frame center. **Right**, **Up** and **Out** use blocks, including fractions and negative values. On floor portals, **Up** points north and **Out** points toward the sky. **Center layer** resets all three offsets.

**Float** moves the particles up and down. For rings, spirals, helices and vortices, **Add rotation** applies extra rotation in radians per second. Use a negative rate to reverse it or zero to stop the extra rotation. These animation settings stay in your project. The server pack repeats the chosen frame.

## Addons

Open [Addons in the editor](/editor/?tab=addons) and use **Portal orientation** to choose **Vertical**, **Horizontal** or **Both**. The last two modes require the [Horizontal Portals add-on](/docs/addons/free-addons/horizontal-portals-addon/). This choice goes into the portal YAML.

### Opening conditions and messages

Install the add-on for each rule you use. The controls write these settings to the portal file.

- **[Permission node](/docs/addons/premium-addons/permissions-addon/)** requires a player permission to light or use the portal. Clear the node to remove the requirement. Leave **Denial message** empty for a silent refusal.
- **[World time](/docs/addons/premium-addons/daylightsensor-addon/)** opens the portal between two ticks in the entrance world. For an overnight window, start at 20000 and end at 6000. Both endpoints count. Choose **Always open** to remove this restriction.
- **[Weather restrictions](/docs/addons/premium-addons/weather-addon/)** lists the conditions that close the portal. Select both rain and thunder to allow travel only in clear weather. Selecting all three prevents travel in any weather.
- **[Message on use](/docs/addons/premium-addons/message-on-use-addon/)** sends a message to the player after a successful trip. Use `&` color codes, for example `&aWelcome to the garden!`.

When you open a file with a setting the editor cannot interpret, it leaves that setting in place and shows a warning. Edit the original YAML to change it.

### Destination generator

Leave **Off** selected when your world is already loaded. To create a world with the [Custom Worlds add-on](/docs/general-info/worlds-dimensions/#create-a-destination-with-custom-worlds), enter a fresh **Target Dimension** under Settings. In Addons, choose **Terrain** for the add-on’s normal generator or **Void** for an empty world. Pick the environment and optionally enter a signed 64-bit seed as decimal digits.

World generation can start as soon as the server loads the enabled portal definition. Review the world name before installing the file. **Bedrock spawn platform** places a 3 × 3 floor at spawn in a new VOID origin chunk. Prepare a safe landing where the portal will actually lead.

### Add-on checklist

The **Addons** tab also saves a checklist with your project. Install the corresponding server add-ons separately. Check each [add-on’s configuration](/docs/addons/what-are-addons/) for the YAML settings it reads. Existing add-on settings are preserved when you open a server portal file.

Finish by [downloading the portal](/docs/portal-creator/downloading-the-file/).
