---
title: Events
date_created: 08-13-2022
last_updated: 08-13-2022
description: Events reference
---

# Events

## [CustomPortalUseEvent](https://astaspasta.alwaysdata.net/javadocs/me/xxastaspastaxx/dimensions/events/CustomPortalUseEvent.html)

Dimensions fires this event before travel. Cancel it to deny the use. Call `disableTeleport()` when an add-on handles the action itself, for example by issuing a command or sending a proxy request.

Register a callback during the event if your add-on needs to wait for the result.

- `onTeleportResult` reports success for travel while the entrance still exists. Use this when changing the entrance, such as decrementing its remaining uses.
- `onUseResult` reports successful travel even if an earlier listener closed the entrance. It also counts an uncancelled command or proxy handoff. It cannot confirm arrival on another server.

Both callbacks receive `false` for a cancelled use. Managed callbacks run on the source region. Schedule changes to a player on that player's entity scheduler if they may have moved. Events created by external dispatchers with the three-argument constructor report the current cancellation state immediately.

## [CustomPortalIgniteEvent](https://astaspasta.alwaysdata.net/javadocs/me/xxastaspastaxx/dimensions/events/CustomPortalIgniteEvent.html)

The event is fired when a portal is being ignited

If the event is canceled the portal will not be ignited

## [CustomPortalBreakEvent](https://astaspasta.alwaysdata.net/javadocs/me/xxastaspastaxx/dimensions/events/CustomPortalBreakEvent.html)

The event is fired when a portal is being broken

If the event is canceled the portal will not break

If you use the **Dimensions#getCompletePortalManager()#removePortal()**

Then you may want to revert the block states or the situation that caused the event because the portal will stay lit but the frame might be missing (in case you run the command when blocks break, etc)
