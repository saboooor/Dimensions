# Cross-server portals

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

Install a matching plugin on the proxy and configure the routes using the [BungeeCord](../dimensions-bungee/README.md) or [Velocity](../dimensions-velocity/README.md) instructions. The plugins communicate on `dimensions:addons`.

See the [cross-server setup guide](https://dimensions.luminescent.dev/docs/addons/premium-addons/proxy-addon/) for both halves of the installation and a return-trip test.
