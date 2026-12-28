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

## Addons

Open [Addons in the editor](/editor/?tab=addons) and use **Portal orientation** to choose **Vertical**, **Horizontal** or **Both**. The last two modes require the [Horizontal Portals add-on](/docs/addons/free-addons/horizontal-portals-addon/). This choice goes into the portal YAML.

The **Addons** tab also saves a checklist with your project. Install the corresponding server add-ons separately. Check each [add-on’s configuration](/docs/addons/what-are-addons/) for the YAML settings it reads. Existing add-on settings are preserved when you open a server portal file.

Finish by [downloading the portal](/docs/portal-creator/downloading-the-file/).
