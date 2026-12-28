---
title: Example Addon
date_created: 08-13-2022
last_updated: 12-27-2026
description: Show explosion particles when a player with permission ignites a portal
---

# Example Addon

This example follows the [bundled Java provider](https://github.com/saboooor/Dimensions/tree/main/addons/example-addon). A player with `dimensions.exampleaddon.explosion` triggers five explosion particles at the portal center. The effect deals no damage.

## Add the listener

After [setting up Gradle](/docs/dimensions-api/setting-up/), save the class as `src/main/java/me/xxastaspastaxx/dimensions/addons/exampleaddon/DimensionsExampleAddonMain.java`.

```java
package me.xxastaspastaxx.dimensions.addons.exampleaddon;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public class DimensionsExampleAddonMain extends DimensionsAddon implements Listener {
  public DimensionsExampleAddonMain() {
    super("ExampleAddon", "4.0.3", "Show particles on ignition", DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions plugin) {
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
  }

  @EventHandler(ignoreCancelled = true)
  public void onIgnite(CustomPortalIgniteEvent event) {
    if (!(event.getEntity() instanceof Player player)
        || !player.hasPermission("dimensions.exampleaddon.explosion")) return;

    var center = event.getCompletePortal().getCenter();
    center.getWorld().spawnParticle(
        DimensionsUtils.getParticle("EXPLOSION", "EXPLOSION_NORMAL"), center, 5);
  }
}
```

## Load and test

1. Add the [service descriptor](/docs/dimensions-api/creating-an-addon/#service-descriptor) with the class name shown there.
2. Run `./gradlew build` and copy the JAR from `build/libs/` into `plugins/Dimensions/Addons/`. Keep only one copy of the provider, including the bundled example.
3. Restart and run `/dim addons ExampleAddon`. The listing shows the target version passed to `super`. The bundled module targets 4.0.0, while this example targets 4.0.3.
4. Ignite a portal with the permission, then repeat without it. Only the first ignition should display the extra particles. An ignition with no player also skips the effect.
