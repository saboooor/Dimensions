# Dimensions3

Dimensions lets server owners build custom Minecraft portals with their own frames, destinations and travel rules. This repository contains the Paper plugin, [add-ons](addons/), proxy plugins and the [website](website/).

[Spigot](https://www.spigotmc.org/resources/dimensions-custom-portals.83982/) · [Documentation](https://dimensions.luminescent.dev/docs/) · [Portal editor](https://dimensions.luminescent.dev/editor/) · [Add-on API](https://dimensions.luminescent.dev/docs/dimensions-api/setting-up/) · [Original free add-ons](https://github.com/xXastaspastaXx/Dimensions-3-Free-Addons)

## Install on a server

The current build targets Java 21, the Paper 1.21 API and PacketEvents 2.12.0. Back up the server before upgrading. The [installation guide](bundle/INSTALL.md) explains which files belong on the server and on the proxy.

1. Install PacketEvents separately and copy the Dimensions JAR from the bundle’s `server/plugins/` directory to `plugins/`.
2. Copy only the optional add-ons you need into `plugins/Dimensions/Addons/`. Restart and check `/dim addons`.
3. Create a portal in the editor. Check [Settings](https://dimensions.luminescent.dev/editor/?tab=settings), especially **Enable Portal on Server** and **Target Dimension**. Both bundled example definitions start disabled.
4. Choose **Download**, place the YAML file in `plugins/Dimensions/Portals/` and run `/dim reload`. Check the console for skipped definitions.

**Upgrade note**  [Limited Uses](addons/limited-uses/README.md) now defaults to closing the entrance while preserving the frame. Review existing limits and timers, including quoted values, before updating. [Custom Worlds](website/src/routes/docs/general-info/worlds-dimensions/index.md) can create a destination when an enabled portal loads.

## Edit a portal

- Choose outer dimensions from 3 to 128 blocks per side. Older projects with a minimum width of two still open. Increase it to at least three to leave an opening.
- **Save file** creates a `.dimensions.json` project with editable settings, add-on selections and particle layers. **Open file** restores it without signing in or updating a saved portal. **Undo** brings back the previous draft.
- **Open file** also reads a single `.yml` or `.yaml` document with `Portal.Frame.Material`. Files can be up to 1 MiB. Remove aliases and merge keys first. Keep the original because YAML export omits comments, formatting and editable particle layers.
- The legacy filename `gate.yaml` gives the ID `gate.yaml`. A download named `gate.yaml.yml` has that same ID. [Replace the original safely](website/src/routes/docs/portal-creator/downloading-the-file/index.md) to avoid duplicates.
- In [Addons](https://dimensions.luminescent.dev/editor/?tab=addons), configure access rules, messages, orientation and optional world generation. Install each corresponding add-on on the server.
- In [Particles](https://dimensions.luminescent.dev/editor/?tab=particles), choose **Download portal and pack (.zip)** to [repeat a snapshot of the preview](website/src/routes/docs/addons/premium-addons/particles-addon/index.md#particles-editor). Save the project separately to keep the animation editable.

## Build and verify

Use the Gradle wrapper with a JDK 21 toolchain. Compiling the plugin requires the maintainer’s local implementation of the edition check. That file is excluded from Git and the public source archive. Add-on authors can use the [API setup guide](website/src/routes/docs/dimensions-api/setting-up/index.md) with a compiled plugin JAR.

```sh
./gradlew build check test spotlessCheck
```

The main JAR goes into `build/libs/`. The build also collects add-ons into `bundle/addons/` and `bundle-demo/addons/`. To create and check just the install archive without updating those folders, run the following command.

```sh
./gradlew :bundleZip :verifyBundle
```

The verified `build/distributions/dimensions-<version>-bundle.zip` separates the plugin, optional extensions, proxy plugins and example. The [website has a separate build](website/README.md), including local D1 migrations and Worker checks.
