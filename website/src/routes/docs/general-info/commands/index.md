---
title: Commands
date_created: 07-23-2022
last_updated: 12-28-2026
description: Find commands, check permissions and manage portal types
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

## Inspect and browse portals

Use `/dim portal <id>` with `dimensions.command.portal` to check a type’s ID, enabled status, frame, lighter, default wait, exit construction and configured world. For example, `/dim portal aether` can help you check why the bundled example will not light.

In game, look at a lit entrance from within five blocks and use `/dim portal` without an ID. **Linked world** shows the world at the other end of the current link, which can differ from the configured world. **Unlinked** means there is no live link. Inspecting an entrance leaves it unchanged.

Use `/dim portals` with `dimensions.command.portals`. The console prints the loaded types and their status. Players get a menu.

- **My Portals** lists the server’s portal types, 45 per page. Click an entry to inspect it.
- **Browse Portals** also requires `dimensions.forceupdatebrowser`. Click the chest to use the cached list or Shift-click it to refresh. The list is cached for up to 30 hours while you stay connected.
- In the online list, click a portal for its editor link. Shift-click to download its YAML. Stay on the page while it downloads. An existing file with the same ID is left alone.

Give download access only to trusted administrators. Review downloaded files in `plugins/Dimensions/Portals/` before reloading, especially any add-on commands, permissions and world generation settings. The browser downloads the portal definition. Install required add-ons and particle packs separately.

## Reload portal definitions

Run `/dim reload` with `dimensions.command.reload` to reload the configuration and add-ons.
The message counts enabled and disabled portal types. Saved portal locations restore separately as their regions load.
A warning lists up to three skipped files and tells you how many more to check in the console.

Check the YAML and filenames first. Names cannot contain spaces. If both `gate.yaml` and `gate.yaml.yml` exist, the plugin loads `gate.yaml` because both files use the same ID. Move the extra file out of the portal directory or give it a different ID, then reload.

## Check active add-ons

Use `/dim addons [filter] [page]` in game or from the console with `dimensions.command.addons`. Results show each enabled add-on's name, target Dimensions version, priority and description. The version is the plugin compatibility target declared by the add-on.

- `/dim addons` lists active add-ons alphabetically, five per page.
- `/dim addons portal 2` shows the second page of matches for “portal”.
- `/dim addons 4.0.0` filters by target Dimensions version.

The filter also matches descriptions and priorities. Press Tab to complete an add-on name or a page number. If an expected add-on is missing, check the server log for loading or dependency errors.

## Teleport near an entrance

The PortalTp add-on registers `/dim tpToClosest <portalName> [player]`. Grant `dimensions.command.tpToClosest` only to administrators who should be able to move players.

Use `/dim tpToClosest aether` to find a nearby entrance of that type in your world. From the console, include the exact online player name, for example `/dim tpToClosest aether Alex`. The search uses that player's world and position.

The command checks both sides near the base of the frame. It needs two clear blocks above a supporting surface and leaves the terrain intact. If there is no suitable landing, the entrance disappears, or the target changes worlds during the search, the command stops and reports why.

## Preview portal removal

Administrators with `dimensions.command.clear` can count matching built portals before clearing them.
Use `/dim clear <all/world/portal> --dry-run` or the `clr` alias.

- `/dim clear all --dry-run` counts all loaded portals.
- `/dim clear world_nether --dry-run` counts matches for a world name.
- `/dim clear aether --dry-run` counts matches for a portal ID.

Names are case-insensitive. If a world and a portal ID share a name, either match counts.
The preview leaves portals intact and sends no break events.

Omit `--dry-run` to remove the matches. The command checks the current set again and reports how many removals succeeded. Addons may cancel individual removals. Portal configuration files stay in place.
