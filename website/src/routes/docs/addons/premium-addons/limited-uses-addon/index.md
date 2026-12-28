---
title: Limited uses
date_created: 07-23-2022
last_updated: 12-28-2026
description: Close a portal after a set number of successful trips
---

# Limited uses

Install LimitedUses in `plugins/Dimensions/Addons/` and restart. This example closes the entrance after three successful teleports. Each entrance keeps its own count across saves.

```yaml
Addon:
  LimitedUses:
    MaxUses: 3
    Action: Close
```

Use a positive whole number for `MaxUses` or set it to zero to turn off the limit. A trip in progress reserves a use until it finishes. A failed or cancelled trip returns that use. With Hub World, portals in the configured hub world are exempt.

## Choose an action

- `Close` extinguishes the portal and leaves its frame intact.
- `Destroy` removes the frame too.
- Append `{explode%25}` to either action to trigger an explosion on 25% of successful removals. The chance must be an integer from 0 to 100. An explosion can damage the frame and nearby blocks.

**Upgrading from an older release**  Leaving out `Action` now selects `Close`. Older versions defaulted to `Destroy{explode%100}`. Set that exact action explicitly only if you want the frame removed and an explosion every time. Check any quoted use limits before upgrading, as they now work like unquoted integers.

[Timed portals](/docs/addons/premium-addons/timed-portals-addon/) support the same actions.
