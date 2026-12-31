# Portal TP Addon

A utility addon for the **Dimensions** plugin that adds a command to **teleport a player to the nearest active portal** of a given type.

## Features
- Provides a `/dim tpToClosest <portalName> [player]` command.
- Finds the nearest entrance of the specified type inside the player's world border and looks for clear ground beside it. The search skips landing spots outside the border and never generates terrain.
- Stops if the portal closes, the world unloads or the border moves past the landing before the player can be moved.
- Useful for server operators or adventure maps that need to programmatically move players to portals.

## Commands
| Command | Description |
|---|---|
| `/dim tpToClosest <portalName> [player]` | Teleport a player to the nearest portal of the given type |
