---
title: Unbreakable addon
date_created: 07-27-2022
last_updated: 12-28-2026
description: Make a portal unbreakable by certain sources
---

# Unbreakable addon

Choose which changes the Unbreakable add-on should block for a portal. For example, protect the frame from players and pistons while allowing a player to hit the inside to break the portal.

```yaml
Addon:
  Unbreakable: [PLAYER, PISTON]
```

Use one name or a list. Names are case-insensitive. Remove the setting or use `[]` to clear protection. Check the log after `/dim reload`. An unknown cause prevents that portal type from loading.

## Causes

- `PLAYER` covers players breaking frame blocks.
- `PLAYER_INSIDE` covers players hitting the portal interior.
- `ENTITY` covers explosions from entities such as creepers and primed TNT.
- `BLOCK_PHYSICS` covers block explosions and environmental changes such as burning and decay.
- `PISTON` covers piston movement.
- `BLOCK_BEHAVIOUR` and `REDSTONE` apply to changes reported with those causes.
- `PLUGIN` can prevent removal by commands and other add-ons, including expiry.
- `DISPENSER`, `FLUID` and `UNKNOWN` apply only when a break event reports that cause.

## Protect a portal from explosions

`EXPLOSION` combines `ENTITY` and `BLOCK_PHYSICS`. To block both sources, including the other changes covered by `BLOCK_PHYSICS`, use the following rule.

```yaml
Addon:
  Unbreakable: EXPLOSION
```

Protection applies to the portal blocks hit by the blast. Nearby terrain can still take damage.
