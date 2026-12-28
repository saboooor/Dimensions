# Hub World Addon

Send players to a shared hub and let them return to the last portal they used.
Each player has a separate return location. A failed or redirected trip leaves
the previous location intact.

## Single hub world

Light one portal of this type in the named world. Other portal types can share
the world. Travel stops if the hub or the player's return portal is unavailable.

```yaml
Addon:
  Hub:
    World: "lobby"
```

## Multiple hub portals

Omit `Addon.Hub.World` or set it to `false` to use a list. The entries point
inside portal frames. Choose `firstToLast` for the first available portal or
`random` to pick from the available portals of this type.

```yaml
Addon:
  Hub:
    Portals:
      Mode: firstToLast
      List:
        - "lobby,10,64,10"
        - "lobby,30,64,10"
```

Use `/dim addHub` while looking at a portal to add it to the list, then run
`/dim reload`. Breaking a hub leaves the configured coordinates available for
rebuilding. Return locations move to another lit hub if one is available.
