---
title: Random location
date_created: 08-08-2022
last_updated: 12-28-2026
description: Choose a random horizontal offset for each trip or reuse a linked exit
---

# Random location

Install RandomLocation in `plugins/Dimensions/Addons/` and restart. Add these settings to the portal file.

```yaml
Addon:
  RandomLocation:
    Range: 500
    AllowLinkTp: false
```

Use a positive whole number for `Range`. The add-on chooses X and Z offsets independently between `-Range` and `+Range`, including both endpoints. It applies the offsets before [destination scaling](/docs/general-info/worlds-dimensions/#control-exit-coordinates) and the normal landing search. Zero disables the feature.

With `AllowLinkTp: false`, each trip ignores any existing link and leaves it intact. Set it to `true` to reuse a linked exit or let a newly found exit become the destination for future trips. The older `AllowLink` spelling also works. If both are set, `AllowLinkTp` wins.

To skip building a frame at the new destination, turn off **Auto-Build Exit Portal** in [Settings](/editor/?tab=settings) or set `Options.ExitPortal.Enable` to `false`.
