---
title: Get Started
date_created: 07-23-2022
last_updated: 07-23-2022
description: Getting started with Dimensions
---

# Commands

You can use **/dim help** and all the commands will appear there.

There is also the command **/dim perms** that will show you the permissions for each command

## Preview portal removal

Administrators with `dimensions.command.clear` can count matching built portals before clearing them.
Use `/dim clear <all/world/portal> --dry-run` or the `clr` alias.

- `/dim clear all --dry-run` counts all loaded portals.
- `/dim clear world_nether --dry-run` counts matches for a world name.
- `/dim clear aether --dry-run` counts matches for a portal ID.

Names are case-insensitive. If a world and a portal ID share a name, either match counts.
The preview leaves portals intact and sends no break events.

Omit `--dry-run` to remove the matches. The command checks the current set again and reports how many removals succeeded. Addons may cancel individual removals. Portal configuration files stay in place.
