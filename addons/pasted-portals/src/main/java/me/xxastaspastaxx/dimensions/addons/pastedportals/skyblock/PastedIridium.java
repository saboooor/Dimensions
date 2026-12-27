package me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock;

import com.iridium.iridiumskyblock.api.IridiumSkyblockAPI;
import com.iridium.iridiumskyblock.api.IslandCreateEvent;
import com.iridium.iridiumskyblock.api.IslandDeleteEvent;
import com.iridium.iridiumskyblock.database.Island;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.pastedportals.DimensionsPastedPortalsAddon;
import me.xxastaspastaxx.dimensions.addons.pastedportals.PortalSignScanner;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public class PastedIridium implements Listener {

  DimensionsPastedPortalsAddon main;

  World world;

  public PastedIridium(DimensionsPastedPortalsAddon main) {
    this.main = main;

    world = IridiumSkyblockAPI.getInstance().getWorld();

    Bukkit.getServer().getPluginManager().registerEvents(this, main.getPlugin());
  }

  @EventHandler(ignoreCancelled = true)
  public void onIslandCreated(IslandCreateEvent e) {

    onIslandCreate(e.getIslandName());
  }

  public void onIslandCreate(String islandName) {
    DimensionsScheduler.runDelayed(
        main.getPlugin(),
        () -> {
          Island island = IridiumSkyblockAPI.getInstance().getIslandByName(islandName).orElse(null);
          if (island == null) return;
          Location first = island.getMaximumPosition1(world);
          Location second = island.getMaximumPosition2(world);
          PortalSignScanner.scanArea(
              main.getPlugin(),
              world,
              Math.min(first.getBlockX(), second.getBlockX()),
              Math.min(first.getBlockZ(), second.getBlockZ()),
              Math.max(first.getBlockX(), second.getBlockX()),
              Math.max(first.getBlockZ(), second.getBlockZ()));
        },
        20);
  }

  @EventHandler(ignoreCancelled = true)
  public void onIslandDeleted(IslandDeleteEvent e) {
    onIslandDelete(e.getIsland());
  }

  public void onIslandDelete(Island island) {
    IslandPortals.remove(
        world, center -> island.isInIsland(center.getBlockX(), center.getBlockZ()));
  }
}
