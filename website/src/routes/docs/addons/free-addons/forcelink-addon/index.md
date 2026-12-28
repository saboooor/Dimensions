---
title: ForceLink addon
date_created: 08-13-2022
last_updated: 08-13-2022
description: Manage local portal pairs and clear pending selections.
---

# Force Link

Players with `dimensions.command.forceLink` can link two built portals manually.

1. Look at the inside of the first portal from within five blocks and run `/dim forceLink select`.
2. Look at the other portal and run `/dim forceLink set`. The two portals now lead to each other.

Use `/dim forceLink cancel` from anywhere to clear your pending selection. Existing links stay intact. Logging out or breaking the selected portal also clears your selection.

## Remove a local link

Look at either end and run `/dim forceLink unlink`. This removes the outgoing link and the matching return link. Both portals stay built, and any pending selection stays selected. If a portal normally links automatically, using it again can create a new link.

The command leaves proxy links and Better Portals views under their own add-ons' control.
