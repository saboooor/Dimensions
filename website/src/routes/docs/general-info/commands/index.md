---
title: Get Started
date_created: 07-23-2022
last_updated: 07-23-2022
description: Getting started with Dimensions
---

# Commands

Use `/dim help` to list regular commands and `/dim adminHelp` to list admin commands.
The corresponding permission lists are `/dim perms` and `/dim aperms`.

Each list accepts a case-insensitive filter followed by an optional page number.
Search command names, aliases, or descriptions. The permission lists also match permission nodes.

- `/dim help 2` opens the second page of regular commands.
- `/dim adminHelp portal` finds admin commands related to portals.
- `/dim aperms dimensions.command 2` opens the second page of matching permissions.

Each page shows up to five matches. Press Tab after a filter to see the available pages.

## Preview portal removal

Administrators with `dimensions.command.clear` can count matching built portals before clearing them.
Use `/dim clear <all/world/portal> --dry-run` or the `clr` alias.

- `/dim clear all --dry-run` counts all loaded portals.
- `/dim clear world_nether --dry-run` counts matches for a world name.
- `/dim clear aether --dry-run` counts matches for a portal ID.

Names are case-insensitive. If a world and a portal ID share a name, either match counts.
The preview leaves portals intact and sends no break events.

Omit `--dry-run` to remove the matches. The command checks the current set again and reports how many removals succeeded. Addons may cancel individual removals. Portal configuration files stay in place.
