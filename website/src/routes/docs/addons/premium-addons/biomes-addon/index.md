---
title: Biomes
date_created: 11-01-2022
last_updated: 12-28-2026
description: Restrict portal ignition and travel by entrance biome
---

# Biomes

Place the Biomes add-on JAR in `plugins/Dimensions/Addons` and restart the server. To allow a portal only in plains and forests, add this to its YAML file.

```yaml
Addon:
  Biomes:
    Allowed: [plains, forest]
    DenyMessage: "&cBuild this portal in a forest or on the plains."
```

The add-on checks the biome at the center of the entrance on ignition and use. Names accept an optional `minecraft:` prefix. Comma-separated text such as `"plains,forest"` also works.

To allow every biome except deserts, use `Allowed: [all, "!desert"]`. Quote entries starting with `!` in YAML. Exclusions take precedence. Omit `Allowed` or use `all` for unrestricted travel.

An unknown biome prevents that portal definition from loading. Check the server log for the file and name to correct before running `/dim reload`.
