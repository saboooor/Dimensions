---
title: Message on use
date_created: 07-23-2022
last_updated: 12-28-2026
description: Send a message to a player after a successful portal use
---

# Message on use

Install the MessageOnUse add-on. Enter **Message on use** in the [editor’s Addons tab](/editor/?tab=addons) or add it to your portal file. Use `&` for color codes.

```yaml
Addon:
  MessageOnUse: "&aWelcome to the workshop!"
```

Players see the message after a successful trip. Cancelled or failed trips stay silent. Command-only portals and outgoing proxy transfers send the message when the action is handed off.

Set the value to `none` or remove the setting to turn it off.
