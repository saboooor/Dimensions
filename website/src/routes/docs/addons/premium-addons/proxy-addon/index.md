---
title: Cross-server portals
date_created: 10-31-2022
last_updated: 12-28-2026
description: Connect two Paper servers through BungeeCord or Velocity
---

# Cross-server portals

Players can travel between servers using the same portal type. You need the add-on on each backend and one plugin for the proxy. Use the files from the same Dimensions bundle.

## Set up the Paper servers

Install Dimensions and its dependencies on every participating Paper server. Copy `ProxyAddon-4.0.1.jar` from `optional/Addons/` to `plugins/Dimensions/Addons/` on each one. Restart and check that `/dim addons` lists `DimensionsProxyAddon`.

Create the same enabled portal type on both servers. For example, use `plugins/Dimensions/Portals/garden.yml` on each and keep the frame limits and orientation compatible. Merge these keys into the portal file, including the `Addon` heading.

```yaml
Enable: true
Addon:
  Bungee:
    Enable: true
    DestWorld: world
```

Both proxies use the `Bungee` keys. Set `DestWorld` on **each receiving server** to a world loaded there. This is the default for arrivals without a saved link. A linked exit supplies its own world and position. The proxy chooses the server.

## Choose one proxy

This example sends players using `garden.yml` to the server named `survival`. From `survival` the same portal leads back to `lobby`. Use the server names registered on your proxy. Match capitalization and use the portal ID, which is `garden` in this example.

### BungeeCord

Install `proxy/bungeecord/DimensionsBungee-4.0.1.jar` in the BungeeCord proxy’s `plugins/` folder. Start the proxy once to create `plugins/DimensionsBungee/config.yml`. Edit that file and restart the proxy to apply the routes.

```yaml
configVersion: "1.0.0"
fallbackServer: "lobby"
Portals:
  - "garden->survival"
  - "survival->garden->lobby"
```

### Velocity

Install `proxy/velocity/DimensionsVelocity-4.0.1.jar` in the Velocity proxy’s `plugins/` folder. Start the proxy once to create `plugins/dimensionsvelocity/config.toml`. Edit that file and restart the proxy to apply the routes.

```toml
config-version = "1.0.0"
fallbackServer = "lobby"
Portals = [
  "garden->survival",
  "survival->garden->lobby"
]
```

## How the proxy chooses a destination

A saved link takes precedence. For an unlinked portal, the proxy checks `source->portal->target` before `portal->target`. The last entry for a given rule wins. Invalid rows are logged and skipped.

The proxy uses `fallbackServer` if no rule matches or a rule points back to the current server. Leave it empty to disable that fallback. A missing target server or failed connection does not trigger a second connection attempt.

## Test a round trip

1. Run `/dim reload` on both Paper servers. Check that neither skipped the portal definition.
2. Connect through the proxy to `lobby`. Light a fresh `garden` portal and enter it. Confirm that you reach the configured world on `survival`.
3. Use the exit to return to `lobby`. Test a fresh, unlinked portal when checking a new routing rule.
4. If the server changes but the portal transfer fails, check the receiving server’s add-on, portal ID, frame limits, orientation and loaded world. The backend keeps an arrival for up to 30 seconds while waiting for the player to join.
