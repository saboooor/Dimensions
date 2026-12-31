# Limited Uses Addon

A portal durability addon for the **Dimensions** plugin that gives portals a **maximum number of uses** before they are automatically closed or destroyed.

## Features
- Counts successful local travel and uncancelled handoffs to commands or a proxy. A handoff counts when Dimensions passes control to the add-on, even if a remote transfer later fails.
- Cancelled uses and failed local teleports leave the remaining uses unchanged.
- When the use limit is reached, the portal can either:
  - **Close** — the portal is de-ignited (frame remains intact).
  - **Destroy** — remove matching frame blocks. Keep shared portal blocks, blocks with stored data, and blocks replaced with a different material.
- Integrates with the Hub World addon to optionally exclude hub-side portal uses from the count.
- Limit and action are configurable per portal.

## Configuration
Add the following to your portal's configuration file:
```yaml
Addon:
  LimitedUses:
    MaxUses: 10
    Action: "Close"    # Options: Close, Destroy
```

**Upgrade note**  A missing `Action` now defaults to `Close`, preserving the frame.
Earlier versions used `Destroy{explode%100}` when the action was missing. Set that
value explicitly only if you want to remove the frame and trigger an explosion
on every successful expiry. Both use limits and timers accept `Close` or
`Destroy`, optionally followed by `{explode%25}` for a 25% chance of an explosion.
Malformed actions prevent the portal definition from loading.

The block checks apply to direct frame removal. An explicitly enabled explosion
can still damage nearby builds.
