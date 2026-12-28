---
title: Daylight sensor
date_created: 07-23-2022
last_updated: 12-28-2026
description: Limit portal ignition and use to a window of world time
---

# Daylight sensor

Install the DayLightAddon JAR in `plugins/Dimensions/Addons`. In the portal file, set the start and end of the allowed window in world ticks. This example keeps a portal open from tick 20000 through the start of the next Minecraft day and up to tick 6000.

In the [editor’s Addons tab](/editor/?tab=addons), use **World time** to change both endpoints and the outside-hours message. Select **Always open** to remove the time restriction.

```yaml
Addon:
  DayLightSensor:
    StartAllow: 20000
    StopAllow: 6000
    DenyMessage: "&cThe portal is closed until tick 20000."
```

Use whole numbers from 0 to 24000. Both endpoints are included. When the start exceeds the end, the allowed window wraps through tick zero. Equal values disable the rule. Quoted integers from older files also work.

The add-on checks the entrance world's time when players light or use the portal. Existing portals can restore during a closed window and become usable when the window opens. Automatically built exits can still be created.
