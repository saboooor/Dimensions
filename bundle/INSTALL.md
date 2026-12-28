# Installing Dimensions

Back up the server and the `plugins/Dimensions` folder before upgrading. Stop the server before changing JARs. Extract this archive into a temporary folder so you can choose the extensions your server needs.

1. Install the PacketEvents plugin for your server in `plugins/`. Dimensions targets the Paper 1.21 API, Java 21 and PacketEvents 2.12.0. PacketEvents is a separate download.
2. Copy the Dimensions JAR from `server/plugins/` into the server’s `plugins/` folder. Replace the old version and keep just one copy.
3. For each optional feature, check the [add-on guide](https://dimensions.luminescent.dev/docs/addons/what-are-addons/) for dependencies and availability in your edition. Copy the selected JARs from `optional/Addons/` into `plugins/Dimensions/Addons/`. The capital A matters on case-sensitive filesystems.
4. Start the server, check its log for missing dependencies and use `/dim addons` to see which extensions are active.
5. [Create a portal](https://dimensions.luminescent.dev/docs/), enable it, and put its `.yml` file in `plugins/Dimensions/Portals/`. Use `/dim reload` to apply configuration changes. Restart after changing JARs.

## Proxy networks

For cross-server travel, put ProxyAddon in the Dimensions add-on folder on each participating server. Copy the matching JAR from either `proxy/bungeecord/` or `proxy/velocity/` to the proxy’s own `plugins/` folder. See the [proxy configuration guide](https://dimensions.luminescent.dev/docs/addons/premium-addons/proxy-addon/).

## Developers

The `examples/` directory contains a sample extension. It is unnecessary for regular play. See the [add-on API guide](https://dimensions.luminescent.dev/docs/dimensions-api/setting-up/) to build your own.

The [Dimensions repository](https://github.com/saboooor/Dimensions) contains the plugin and add-on projects. This archive includes the repository’s `LICENSE` file.
