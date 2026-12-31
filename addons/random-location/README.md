# Random Location Addon

A teleportation addon for the **Dimensions** plugin that sends players to a **random location** near the portal's center when they use it, instead of a fixed destination portal.

## Features
- Teleports the player to a random X/Z coordinate within a configurable range from the portal's center.
- With `Options.ExitPortal.Enable: false`, use a checked landing point without creating an exit frame.
- Can optionally allow the portal to still link to a destination even with random teleportation enabled.
- The world and Y-coordinate are determined by the portal's standard destination logic.

## Configuration
Add the following to your portal's configuration file:
```yaml
Addon:
  RandomLocation:
    Range: 500         # Maximum offset per horizontal axis before scaling
    AllowLinkTp: false # Set to true to reuse a linked destination
```

A positive range enables random travel. With `AllowLinkTp: false`, each trip ignores any existing link and leaves it intact. With `true`, a new exit can become the linked destination. The older `AllowLink` spelling is also supported. `AllowLinkTp` takes precedence if both are present.

If a direct landing happens to be inside another portal, step out and back in to use it. The arrival does not create a link or trigger a second trip. A landing that would place a support block inside another portal fails without changing the portal.
