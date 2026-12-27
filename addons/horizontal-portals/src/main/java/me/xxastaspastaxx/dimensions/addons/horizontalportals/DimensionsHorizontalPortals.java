package me.xxastaspastaxx.dimensions.addons.horizontalportals;

import java.util.ArrayList;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntity;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntitySand;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntitySolid;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntityText;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.util.Vector;

public class DimensionsHorizontalPortals extends DimensionsAddon implements Listener {

  // private Plugin pl;

  public DimensionsHorizontalPortals() {
    super(
        "DimensionsHorizontalPortalsAddon",
        "4.0.0",
        "Horizontal portals",
        DimensionsAddonPriority.LOW);
  }

  @Override
  public void onEnable(Dimensions pl) {
    // this.pl = pl;

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postPortalIgnite(CustomPortalIgniteEvent e) {

    CompletePortal complete = e.getCompletePortal();
    Object option = getOption(complete, "horizontalPortal");
    if (option == null) return;
    if (!(complete.getPortalGeometry() instanceof HorizontalPortalGeometry)) return;
    CustomPortal customPortal = complete.getCustomPortal();

    complete.getPortalEntities().clear();
    PortalGeometry geom = complete.getPortalGeometry();

    Vector min = geom.getInsideMin();
    Vector max = geom.getInsideMax();

    ArrayList<PortalEntity> spawnedEntities = new ArrayList<PortalEntity>();
    for (double x = min.getX(); x <= max.getX(); x++) {
      for (double z = min.getZ(); z <= max.getZ(); z++) {
        Location loc = new Location(complete.getWorld(), x, min.getY(), z);

        if (customPortal.getInsideSprite() != null) {
          spawnedEntities.add(new PortalEntityText(loc, customPortal, BlockFace.UP));
          spawnedEntities.add(new PortalEntityText(loc, customPortal, BlockFace.DOWN));
        }

        if (customPortal.getInsideMaterial() != null) {
          PortalEntity entity;
          if (customPortal.getInsideMaterial().isSolid()
              || customPortal.getInsideMaterial() == Material.NETHER_PORTAL
              || customPortal.getInsideMaterial() == Material.END_GATEWAY) {
            entity =
                new PortalEntitySand(
                    loc, customPortal.getCombinedID(false), customPortal.getInsideSprite() != null);
          } else {
            entity =
                new PortalEntitySolid(
                    loc,
                    customPortal.getInsideBlockData(false),
                    customPortal.getInsideSprite() != null);
          }
          spawnedEntities.add(entity);
        }
      }
    }

    complete.getPortalEntities().addAll(spawnedEntities);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void postPortalUse(CustomPortalUseEvent e) {
    // Core travel builds after all handlers have run and the destination region is loaded.
    // Preserve the synchronous event contract for other plugins dispatching their own use.
    if (e.isManagedTeleport()
        || e.getDestinationPortal() != null
        || e.getDestinationOverride() != null) return;
    var portal = e.getCompletePortal();
    if (!(portal.getPortalGeometry() instanceof HorizontalPortalGeometry)
        || !portal.getCustomPortal().canBuildExitPortal()) return;
    if (!Bukkit.isOwnedByCurrentRegion(portal.getDestinationLocation(null, null))) {
      e.setCancelled(true);
      return;
    }
    var destination = portal.getDestinationPortal(true, null, null);
    if (destination == null) e.setCancelled(true);
    else e.setDestinationPortal(destination);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    String s = portalConfig.getString("Addon.HorizontalPortal", "");
    if (!s.equals("true") && !s.equals("both")) return;

    setOption(portal, "horizontalPortal", s);

    PortalGeometry.setCustomGeometry(portal, new HorizontalPortalGeometry(null, null));

    return;
  }
}
