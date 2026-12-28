package me.xxastaspastaxx.dimensions.addons.randomlocation;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DimensionsRandomLocation extends DimensionsAddon implements Listener {

  public DimensionsRandomLocation() {
    super(
        "DimensionsRandomLocationAddon",
        "4.0.0",
        "Teleport players to a random location",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent e) {

    CompletePortal complete = e.getCompletePortal();
    if (!(getOption(complete, "randomTPRange") instanceof Integer range) || range <= 0) return;
    boolean allowLink = Boolean.TRUE.equals(getOption(complete, "randomTPAllowLink"));
    if (allowLink && complete.getLinkedPortal() != null) return;

    Location source =
        complete
            .getCenter()
            .clone()
            .add(
                DimensionsUtils.getRandom(-range, range),
                0,
                DimensionsUtils.getRandom(-range, range));
    // Resolve the world ratio once. The dispatcher owns loading, placement and cancellation.
    e.setDestinationLocation(complete.getDestinationLocation(source, null), allowLink);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    int range = PortalConfiguration.integer(portalConfig, "Addon.RandomLocation.Range", 0);
    if (range <= 0) return;
    setOption(portal, "randomTPRange", range);
    String linkKey =
        portalConfig.contains("Addon.RandomLocation.AllowLinkTp")
            ? "Addon.RandomLocation.AllowLinkTp"
            : "Addon.RandomLocation.AllowLink";
    if (PortalConfiguration.flag(portalConfig, linkKey, false))
      setOption(portal, "randomTPAllowLink", true);
  }
}
