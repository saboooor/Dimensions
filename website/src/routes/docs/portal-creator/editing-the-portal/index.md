---
title: Editing the portal
date_created: 07-26-2022
last_updated: 12-28-2026
description: Choose portal materials, preview a frame and reopen an existing portal
---

# Editing the portal

Open the [portal editor](/editor/). You can design and download a portal without signing in.

## Start from a file

Choose **Open file** below the preview. A `.dimensions.json` project restores the editable design, including particle layers. A server `.yml` or `.yaml` file restores portal settings and add-on data. Keep the original YAML to retain its comments and formatting.

The file must be at most 1 MiB. Use a single YAML document containing `Portal.Frame.Material`, without aliases or merge keys. Opening a file replaces only the current draft. **Undo** brings back the previous draft. If you opened a portal you own, **Update** will replace its saved design with the current draft.

## Design the frame

1. Set **Portal ID** to a unique name such as `garden_gate`. Use letters, numbers, underscores, dashes or dots. The first character cannot be a dot.
2. In **Design**, search **Frame Block** for the material players will place around the opening. Select a tile to preview it.
3. Choose **Portal Inner Block** for the surface that appears after ignition.
4. Under **Dimensions**, set the minimum outer width and height, including both edges. A 4 × 5 frame leaves a 2 × 3 opening. Choose 3–128 blocks per side. Older projects with a minimum width of two still open. Set the width to at least three to leave space inside.

Search by name or ID, such as `minecraft:obsidian`, or browse with **Previous** and **Next**. Select the current block name above the search field to clear the search and return to that tile.

**Max width** and **Max height** limit the largest frames players can build. Set the minimum and maximum to the same number to require an exact size. Raising a minimum also raises the maximum if needed. **Reset maximums** returns to the limits from your file or the automatic values for a new design. The preview shows the minimum frame.

Drag the preview to rotate the frame. Use the mouse wheel or zoom buttons to inspect it. **Reset view** restores the starting angle and fits the whole frame. If your device cannot display WebGL, you can still edit and save the configuration.

Use **Undo** and **Redo** to revisit up to 50 changes. Outside text fields, Ctrl+Z or ⌘Z undoes the last edit. Add Shift to redo it.

Next, [set the destination and ignition item](/docs/portal-creator/extra-options/).
