---
title: How does it work?
date_created: 11-10-2021
last_updated: 12-28-2026
description: Test the bundled glowstone portal and troubleshoot the first trip
---

# Test your first portal

After [installation](/docs/), use the bundled `aether.yml` to make a small portal between two loaded worlds. No add-ons are required for this example.

## Prepare the entrance

1. Make a backup of `plugins/Dimensions/Portals/aether.yml` outside the portal folder.
2. Set `Enable: true` at the top of the file. Under `World`, change `Name` from `world_aether` to the exact name of another loaded world. Leave `Options.ExitPortal.Enable` on if you want Dimensions to build the return frame.
3. Save the file, run `/dim reload` and check that the type is enabled. Use `/dim portal aether` to inspect it.
4. In the starting world, build a standing rectangle four blocks wide and five blocks tall. Use 14 glowstone blocks, including all four corners. The middle should have two blocks of air across and three up.

```text
GGGG
G  G
G  G
G  G
GGGG
```

## Light it and travel

Hold a water bucket and right-click the **top face of a bottom frame block** directly below the opening. The portal should light. With the default settings in Survival, the bucket comes back empty after a successful ignition.

Step into the portal and stay inside for four seconds. Leaving cancels the countdown. Creative and spectator players skip that delay. After arrival, step clear of the exit before walking back through it.

## If a step fails

- **The type was skipped.** Read the filename and reason in the console. Keep one file for each portal ID. Check the [configuration example](/docs/configuring-dimensions/portal-configuration/) for YAML nesting.
- **The frame stays dark.** Check the outer dimensions, material, empty opening, lighter and allowed source worlds. Check any permission, time or weather restrictions from installed add-ons.
- **Travel never starts.** Check that the destination world is loaded and has a safe landing inside the border. Look at a lit portal and use [`/dim portal`](/docs/general-info/commands/#inspect-and-browse-portals) to check its link.
