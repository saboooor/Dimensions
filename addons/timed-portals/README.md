# Timed Portals Addon

A lifecycle addon for the **Dimensions** plugin that automatically **extinguishes portals** after a configurable amount of time since they were ignited.

## Features
- Starts a countdown when a portal is ignited.
- Automatically closes (de-ignites) the portal after the configured duration expires.
- Plays optional particle effects from the **Particles** addon during the countdown as a visual warning.
- If a portal is re-ignited before the timer expires, the previous timer is cancelled and a new one starts.
- Cancels the timer and cleans up when the portal is manually destroyed.

## Requirements
- The **Particles** addon must be present (included in this project) for countdown particle effects.

## Configuration
Add the following to your portal's configuration file:
```yaml
Addon:
  TimedPortals:
    DestroyAfterMillis: 10000
    Action: Close
    Effects:
      - '9000->timer1'
```

This closes the portal after ten seconds and plays the optional `timer1` particle pack
after nine seconds. Omit `Effects` if you only need a timer.

The original `DestroyAfter: 200` example also works and uses server ticks.
When both are set, `DestroyAfterMillis` takes precedence. A value of zero disables
the timer. Millisecond delays round up to a full tick. Without Particles, the
timer runs and skips the optional effects.

Use `Destroy` to remove matching frame blocks. Shared portal blocks, blocks with
stored data, and blocks replaced with a different material are preserved during
direct frame removal. An explicitly enabled explosion can still damage nearby builds.
