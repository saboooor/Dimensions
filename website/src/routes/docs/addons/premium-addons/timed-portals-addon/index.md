---
title: Timed portals
date_created: 08-07-2022
last_updated: 12-28-2026
description: Extinguish an entrance after a delay and optionally play a warning effect
---

# Timed portals

Install TimedPortals in `plugins/Dimensions/Addons/` and restart. This portal closes ten seconds after ignition at the normal server tick rate. If the [Particles add-on](/docs/addons/premium-addons/particles-addon/) and the `timer1` pack are installed, the pack plays once at nine seconds.

```yaml
Addon:
  TimedPortals:
    DestroyAfterMillis: 10000
    Action: Close
    Effects:
      - '9000->timer1'
```

- `DestroyAfterMillis` sets the delay in milliseconds. The server rounds up to a whole tick of 50 ms. Actual wall time depends on the server tick rate.
- The older `DestroyAfter` uses ticks. For example, `DestroyAfter: 200` gives the same delay. If both keys are present, the millisecond setting wins. Set it to zero to disable the timer.
- `Action` defaults to `Close`. See [expiry actions](/docs/addons/premium-addons/limited-uses-addon/#choose-an-action) before enabling frame removal or explosions.
- Each optional effect uses `milliseconds->pack`. The delay starts at ignition. Omit `Effects` to use only the countdown. If Particles is missing, the timer still runs.

Breaking the portal cancels its timer and pending effects. Lighting the frame again starts a new countdown.
