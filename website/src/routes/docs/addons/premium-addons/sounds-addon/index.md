---
title: Sounds addon
date_created: 07-16-2026
last_updated: 12-28-2026
description: Customize the sounds of your portals
---

# Portal Sounds

Set the sounds for one portal type. **Ignite** plays when the entrance lights, **Travel** plays at the arrival point, **Ambient** repeats while the entrance is active and **Break** plays when the entrance is destroyed.

## Installation

Copy `PortalSounds-4.0.2.jar` to `plugins/Dimensions/Addons/` on the server. Restart the server and check `/dim addons` for `DimensionsPortalSoundsAddon`.

## Configuration

Add the following settings to a portal file in `plugins/Dimensions/Portals/`. If it already contains an `Addon` section, place `PortalSounds` inside it. Run `/dim reload` after saving.

```yaml
Addon:
  PortalSounds:
    Ignite: block.portal.trigger
    Travel: entity.enderman.teleport
    Ambient: block.portal.ambient
    AmbientFrequency: 80
    Break: none
```

Use Minecraft sound keys, legacy Bukkit names such as `BLOCK_PORTAL_TRIGGER` or a resource pack key such as `my_pack:portal.enter`. Players need the pack to hear its sounds. Set an event to `none` to silence it. Remove the setting to restore its default.

`AmbientFrequency` sets the interval in whole ticks. The default of 80 ticks is about four seconds at 20 ticks per second. Zero, negative numbers, fractions and invalid intervals disable ambient playback. The other three sounds still work.
