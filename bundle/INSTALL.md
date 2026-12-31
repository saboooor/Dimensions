# Installing Dimensions

Back up the server and the `plugins/Dimensions` folder before upgrading. Stop the server before changing JARs. Extract this archive into a temporary folder so you can choose the extensions your server needs.

1. Install the PacketEvents plugin for your server in `plugins/`. Dimensions targets the Paper 1.21 API, Java 21 and PacketEvents 2.12.0. PacketEvents is a separate download.
2. Copy the Dimensions JAR from `server/plugins/` into the server’s `plugins/` folder. Replace the old version and keep just one copy.
3. For each optional feature, check the [add-on guide](https://dimensions.luminescent.dev/docs/addons/what-are-addons/) for dependencies and availability in your edition. Copy the selected JARs from `optional/Addons/` into `plugins/Dimensions/Addons/`. The capital A matters on case-sensitive filesystems.
4. Start the server, check its log for missing dependencies and use `/dim addons` to see which extensions are active.
5. [Create a portal](https://dimensions.luminescent.dev/docs/), enable it, and put its `.yml` file in `plugins/Dimensions/Portals/`. Use `/dim reload` to apply configuration changes. Restart after changing JARs.

## Saved portals

Dimensions queues a snapshot of built portals when the server saves a world. Worlds saved in the same tick share a snapshot. Normal shutdown and `/dim reload` write the current state before returning. To back up or restore `plugins/Dimensions/data/savedPortals.json`, stop the server first. Include the matching world files and portal definitions in the backup.

If a world loads after startup, Dimensions checks its waiting portals as soon as it becomes available. Linked entrances can finish restoring in either order, even across another save and restart. An entrance with a missing frame in a loaded world is discarded. Keep backups before replacing or resetting a world.

Dimensions applies each world's `Worlds` settings in `config.yml` before restoring its portals. If `fallbackWorld` is unavailable at startup, the first loaded world handles returns until the configured world loads. A missing outbound destination still blocks travel.

**Upgrade note**  Check quoted values for `Size`, `MinHeight` and `MaxHeight` before upgrading. They now apply just like unquoted numbers, including in worlds loaded after startup. Use a positive size and whole-number heights. Invalid sizes use the world border. An invalid height range uses the world's height limits.

If the server reports that the file could not be read, Dimensions skips saving over it. Keep a copy of the file, correct the reported problem or restore a backup, then restart the server.

## Proxy networks

For cross-server travel, put ProxyAddon in the Dimensions add-on folder on each participating server. Copy the matching JAR from either `proxy/bungeecord/` or `proxy/velocity/` to the proxy’s own `plugins/` folder. See the [proxy configuration guide](https://dimensions.luminescent.dev/docs/addons/premium-addons/proxy-addon/).

## Developers

The `examples/` directory contains a sample extension. It is unnecessary for regular play. See the [add-on API guide](https://dimensions.luminescent.dev/docs/dimensions-api/setting-up/) to build your own.

The [Dimensions repository](https://github.com/saboooor/Dimensions) contains the plugin and add-on projects. This archive includes the repository’s `LICENSE` file.
