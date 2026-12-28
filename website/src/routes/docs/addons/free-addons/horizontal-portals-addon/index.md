---
title: Horizontal Portals add-on
date_created: 08-07-2022
last_updated: 12-27-2026
description: Allow floor frames and upright frames for the same portal type
---

# Horizontal Portals add-on

Install [Horizontal Portals](/docs/addons/what-are-addons/) on each server that needs floor portals. Use standard frame blocks. Custom frames are unsupported with this add-on.

In the [editor](/editor/), open **Addons → Portal orientation**. The selection updates the portal YAML. The separate checklist only records the add-ons you plan to install.

| Selection | `Addon.HorizontalPortal` | Allowed frames |
| --- | --- | --- |
| Vertical | omitted or `"false"` | Upright only |
| Horizontal | `"true"` | Flat only |
| Both | `"both"` | Upright or flat |

To allow both orientations, include this section in the portal file.

```yaml
Addon:
  HorizontalPortal: "both"
```

## Frame sizes

Flat frames use the width limits on both sides. A width range of 4–8 blocks allows a 4 × 7 floor portal. With no fixed exit width, a new horizontal exit keeps both lengths. A fixed width makes a square horizontal exit. Upright portals use both width and height.

The editor previews the smallest permitted floor frame as a square. In **Both** mode, use **Preview floor** and **Preview upright** to switch views. These buttons leave the YAML unchanged. The particle layer moves with the frame.

When matching size is required, both lengths must agree. Matching the axis also separates horizontal and upright portals. On a proxy network, check that the destination server accepts the incoming orientation.
