package me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock;

import me.xxastaspastaxx.dimensions.addons.pastedportals.DimensionsPastedPortalsAddon;
import me.xxastaspastaxx.dimensions.addons.pastedportals.PortalSignScanner;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import world.bentobox.bentobox.api.events.island.IslandCreateEvent;
import world.bentobox.bentobox.api.events.island.IslandDeleteEvent;
import world.bentobox.bentobox.api.events.island.IslandResetEvent;
import world.bentobox.bentobox.api.events.island.IslandResettedEvent;
import world.bentobox.bentobox.database.objects.Island;

public class PastedBentoBox implements Listener {

  DimensionsPastedPortalsAddon main;

  public PastedBentoBox(DimensionsPastedPortalsAddon main) {
    this.main = main;

    Bukkit.getServer().getPluginManager().registerEvents(this, main.getPlugin());
  }

  @EventHandler(ignoreCancelled = true)
  public void onIslandCreated(IslandCreateEvent e) {
    // blueprintBundle.put(e.getIsland(), e.getBlueprintBundle());
    onIslandCreate(e.getIsland());
  }

  @EventHandler(ignoreCancelled = true)
  public void onIslandReseted(IslandResettedEvent e) {
    onIslandDelete(e.getIsland());
    onIslandCreate(e.getIsland());
  }

  // HashMap<Island, BlueprintBundle> blueprintBundle = new HashMap<Island, BlueprintBundle>();
  @EventHandler(ignoreCancelled = true)
  public void onIslandReseted(IslandResetEvent e) {

    // blueprintBundle.put(e.getIsland(), e.getBlueprintBundle());
  }

  public void onIslandCreate(Island island) {
    // BentoBox's upper bounds are exclusive.
    PortalSignScanner.scanArea(
        main.getPlugin(),
        island.getWorld(),
        island.getMinProtectedX(),
        island.getMinProtectedZ(),
        island.getMaxProtectedX() - 1,
        island.getMaxProtectedZ() - 1);
  }

  @EventHandler(ignoreCancelled = true)
  public void onIslandDeleted(IslandDeleteEvent e) {
    onIslandDelete(e.getIsland());
  }

  public void onIslandDelete(Island island) {
    IslandPortals.remove(
        island.getWorld(), center -> island.inIslandSpace(center.getBlockX(), center.getBlockZ()));
  }
}
