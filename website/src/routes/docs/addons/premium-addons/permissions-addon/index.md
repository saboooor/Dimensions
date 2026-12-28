---
title: Permissions
date_created: 07-23-2022
last_updated: 12-28-2026
description: Require a player permission to light and use a portal
---

# Permissions

Place the Permissions add-on JAR in `plugins/Dimensions/Addons` and restart the server. Grant the permission node to the players or groups that may light and use this portal.

In the [editor’s Addons tab](/editor/?tab=addons), enter a **Permission node** and an optional **Denial message**. Clearing the node removes the requirement. The checklist is a separate reminder to install the JAR.

```yaml
Addon:
  Permission:
    Node: "dimensions.useportal.workshop"
    DenyMessage: "&cOnly workshop members can use this portal."
```

The add-on checks players at ignition and on each use. Other entities and saved portal restores are unaffected. You can use `&` color codes in the denial message. An empty message keeps the denial silent.

Set `Node` to `none` or remove the setting to disable the permission check. A blank node is invalid and prevents that portal definition from loading.
