package me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock;

import com.bgsoftware.superiorskyblock.api.events.IslandChunkResetEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandCreateEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandDisbandEvent;
import com.bgsoftware.superiorskyblock.api.events.PostIslandCreateEvent;
import com.bgsoftware.superiorskyblock.api.island.Island;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import me.xxastaspastaxx.dimensions.addons.pastedportals.DimensionsPastedPortalsAddon;
import me.xxastaspastaxx.dimensions.addons.pastedportals.PortalSignScanner;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class PastedSuperiorSkyblock implements Listener {
  private final DimensionsPastedPortalsAddon main;

  // An island can reset many chunks during creation or disbanding. Treat these as one
  // operation, without keeping disbanded islands alive.
  private final Set<Island> changing =
      Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

  public PastedSuperiorSkyblock(DimensionsPastedPortalsAddon main) {
    this.main = main;
    Bukkit.getPluginManager().registerEvents(this, main.getPlugin());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onIslandCreated(IslandCreateEvent e) {
    changing.add(e.getIsland());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onIslandReady(PostIslandCreateEvent e) {
    Island island = e.getIsland();
    changing.remove(island);
    var min = island.getMinimum();
    var max = island.getMaximum();
    PortalSignScanner.scanArea(
        main.getPlugin(),
        min.getWorld(),
        min.getBlockX(),
        min.getBlockZ(),
        max.getBlockX(),
        max.getBlockZ());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onIslandRegen(IslandChunkResetEvent e) {
    Island island = e.getIsland();
    if (changing.contains(island) || e.getWorld() != island.getMinimum().getWorld()) return;
    PortalSignScanner.scanChunk(
        main.getPlugin(),
        e.getWorld(),
        e.getChunkX(),
        e.getChunkZ(),
        block -> !changing.contains(island) && island.isInside(block.getLocation()));
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onIslandDeleted(IslandDisbandEvent e) {
    Island island = e.getIsland();
    changing.add(island);
    IslandPortals.remove(island.getMinimum().getWorld(), island::isInside);
  }
}
