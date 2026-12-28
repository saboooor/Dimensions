---
title: Creating an addon
date_created: 07-23-2022
last_updated: 12-28-2026
description: Register a Dimensions service provider and check the packaged add-on
---

# Creating an addon

Follow [Setting up](/docs/dimensions-api/setting-up/) to prepare the build.

## Main class

Create a public class extending [DimensionsAddon](https://github.com/saboooor/Dimensions/blob/main/src/main/java/me/xxastaspastaxx/dimensions/addons/DimensionsAddon.java). Give it a public no-argument constructor that passes the add-on name, target Dimensions version, description and priority to `super`.

- Register listeners in `onEnable(Dimensions plugin)`. The plugin calls this again on reload.
- Read per-portal YAML in `registerPortal(YamlConfiguration config, CustomPortal portal)`.
- Cancel your own tasks and release resources in `onDisable()`.

Dimensions enables providers and calls `registerPortal` in priority order, from `HIGHEST` to `LOWEST`. Equal priorities keep their discovery order. Use `NORMAL` unless another add-on depends on your setup. Bukkit event handlers have their own event priorities.

Replacing an add-on JAR requires a server restart. A configuration reload reuses the same provider instances, so clear per-run state in `onDisable()`.

## Service descriptor

Dimensions discovers providers with Java’s `ServiceLoader`. Create this plain text file with no extension.

```text
src/main/resources/META-INF/services/me.xxastaspastaxx.dimensions.addons.DimensionsAddon
```

Put the fully qualified class name on a line by itself. For the [example add-on](/docs/dimensions-api/example-addon/), the file contains the following line.

```text
me.xxastaspastaxx.dimensions.addons.exampleaddon.DimensionsExampleAddonMain
```

## Check the package

Run `./gradlew build` and inspect the JAR with `jar tf build/libs/your-addon.jar`, using its actual filename. Look for the service file directly under `META-INF/services/` and a matching `.class` file under the package path.

Copy the JAR into `plugins/Dimensions/Addons/` and restart the server to discover the new provider. Use [`/dim addons`](/docs/general-info/commands/#check-active-add-ons) to confirm it enabled. If it is missing, check the console for provider loading errors, missing dependencies and version warnings.
