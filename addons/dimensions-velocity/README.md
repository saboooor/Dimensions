# Dimensions for Velocity

Install [ProxyAddon](../proxy-addon/README.md) on each backend. Use the matching proxy plugin from the Dimensions bundle.

This example sends players using `garden.yml` to the server named `survival`. From `survival` the same portal leads back to `lobby`. Use the server names registered on your proxy. Match capitalization and use the portal ID, which is `garden` in this example.

Install `proxy/velocity/DimensionsVelocity-4.0.1.jar` in the Velocity proxy’s `plugins/` folder. Start the proxy once to create `plugins/dimensionsvelocity/config.toml`. Edit that file and restart the proxy to apply the routes.

```toml
config-version = "1.0.0"
fallbackServer = "lobby"
Portals = [
  "garden->survival",
  "survival->garden->lobby"
]
```

A saved link takes precedence. For an unlinked portal, the proxy checks `source->portal->target` before `portal->target`. The last entry for a given rule wins. Invalid rows are logged and skipped.

The proxy uses `fallbackServer` if no rule matches or a rule points back to the current server. Leave it empty to disable that fallback. A missing target server or failed connection does not trigger a second connection attempt.

See the [cross-server setup guide](https://dimensions.luminescent.dev/docs/addons/premium-addons/proxy-addon/) for the backend configuration and a return-trip test.
