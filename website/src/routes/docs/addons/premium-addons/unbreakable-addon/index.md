---
title: Unbreakable addon
date_created: 07-27-2022
last_updated: 12-28-2026
description: Make a portal unbreakable by certain sources
---

# Unbreakable addon

## What does it do?

With Unbreakable addon, you can make a portal indestructible from specific sources such as creeper explosions, or make the portal only breakable by destroying its blocks (and not the inside part of it)

## How is it configured?

```yaml
Addon:
  Unbreakable:
    - "<input>"
```

\<input>:

- PLAYER_INSIDE # player attacks the portal inside (portal entity)
- PLAYER #the destroyer was a player (by breaking the blocks)
- ENTITY # an entity explosion, such as a creeper or primed TNT
- DISPENSER #a dispenser destroyed the portal (currently dispensers do not break the portal)
- PISTON #a piston destroyed the portal
- BLOCK_PHYSICS # environmental damage, including explosions caused by blocks

This option is a list. You can add more options by adding a new line and then another **- \<input>**

## Protect a portal from explosions

Use both causes to protect the frame from entity and block explosions.

```yaml
Addon:
  Unbreakable: [ENTITY, BLOCK_PHYSICS]
```

Protection applies to the portal blocks hit by the blast. Nearby terrain can still take damage. The `BLOCK_PHYSICS` rule also covers other changes such as burning and decay.
