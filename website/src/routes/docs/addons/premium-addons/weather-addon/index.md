---
title: Weather
date_created: 12-28-2026
last_updated: 12-28-2026
description: Restrict portal ignition and travel by world weather
---

# Weather

Place the Weather JAR in `plugins/Dimensions/Addons` and restart the server. Add the conditions that should close this portal to its configuration file.

In the [editor’s Addons tab](/editor/?tab=addons), select the conditions that close the entrance under **Weather restrictions**. Leave all three unselected to allow any weather. The editor warns when every condition is blocked.

```yaml
Addon:
  Weather:
    Disabled: [rain, thunder]
    DenyMessage: "&cWait for clear skies."
```

Use `clear`, `rain` or `thunder`. Rain and thunder are separate conditions. For example, `Disabled: rain` allows thunderstorms. Both a list and a comma-separated string work, and capitalization is optional. Set `Disabled` to `none` or omit it to allow all weather.

Dimensions checks the world containing the entrance when it is lit or used. Saved entrances can restore in any weather. Travel becomes available as soon as the weather permits it.
