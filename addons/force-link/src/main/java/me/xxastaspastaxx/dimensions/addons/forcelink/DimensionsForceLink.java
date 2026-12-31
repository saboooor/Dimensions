package me.xxastaspastaxx.dimensions.addons.forcelink;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public class DimensionsForceLink extends DimensionsAddon implements Listener {

  final ConcurrentMap<UUID, CompletePortal> selections = new ConcurrentHashMap<>();

  @EventHandler
  public void quit(PlayerQuitEvent event) {
    selections.remove(event.getPlayer().getUniqueId());
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void broken(CustomPortalBreakEvent event) {
    selections.values().removeIf(portal -> portal == event.getCompletePortal());
  }

  @Override
  public void onPortalUnload(CompletePortal portal, CompletePortal survivingPartner) {
    selections.values().removeIf(selection -> selection == portal);
  }

  @Override
  public void onDisable() {
    selections.clear();
  }

  public DimensionsForceLink() {
    super(
        "DimensionsForceLink",
        "4.0.0",
        "Forcefully link two portals no matter what",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    Dimensions.getCommandManager()
        .registerCommand(
            new LinkPortalsCommand(
                "forceLink",
                "<select/set/cancel/unlink>",
                new String[0],
                "Link or unlink portals, or cancel a selection",
                "",
                true,
                this));

    Bukkit.getPluginManager().registerEvents(this, pl);
  }
}
