---
title: WorldGuard flags
date_created: 08-26-2022
last_updated: 12-28-2026
description: Control which players may light, use or destroy a portal in a WorldGuard region
---

# WorldGuard flags

Install [WorldEdit](https://dev.bukkit.org/projects/worldedit) and [WorldGuard](https://dev.bukkit.org/projects/worldguard) as server plugins. Put the WorldGuardFlags add-on JAR in `plugins/Dimensions/Addons` and restart the server so Dimensions can register the flags.

| Flag                    | What a deny rule prevents                 |
| ----------------------- | ----------------------------------------- |
| `ignite-custom-portal`  | A player lighting a portal                |
| `use-custom-portal`     | A player traveling through a portal       |
| `destroy-custom-portal` | A player breaking a portal                |

Dimensions checks the region at the center of the entrance. To keep a portal in a region named `lobby` open for travel while preventing players from breaking it, run `/rg flag lobby destroy-custom-portal deny`. Test with a player who lacks WorldGuard bypass.

A compatible flag already registered by another plugin keeps its existing behavior. If the server log reports an incompatible flag type, that flag cannot control the portal. The other two flags still work. Resolve the conflict and restart before relying on the affected restriction.
