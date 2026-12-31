package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.util.Vector;

public class DimensionsPortablePortals extends DimensionsAddon implements Listener {

  // private Plugin pl;

  // portal portals
  // charges
  // timed
  // uses
  // specific lcoation
  // specific world

  public DimensionsPortablePortals() {
    super(
        "DimensionsPortablePortalsAddon",
        "4.0.0",
        "Take portals in your hands",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    // this.pl = pl;

    Dimensions.getCommandManager()
        .registerCommand(
            new SpawnPortalCommand(
                "spawnPortal",
                "-portal <portal> [args...]",
                new String[] {"build"},
                "Build a temporary portal",
                "",
                true,
                this));

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    CompletePortal portal = e.getCompletePortal();
    if (e.getCause() == CustomPortalIgniteCause.LOAD_PORTAL
        && !PortableLimits.restore(portal, System.currentTimeMillis())) {
      e.setCancelled(true);
      return;
    }
    Object world = portal.getTag("portableForceWorld");
    Object position = portal.getTag("portableForceLocation");
    if (world == null && position == null) return;
    if (world instanceof World legacy) world = legacy.getName();
    if (world != null && (!(world instanceof String name) || name.isBlank())) {
      e.setCancelled(true);
      return;
    }
    Vector target = null;
    if (position instanceof Location legacy) {
      target = legacy.toVector();
    } else if (position instanceof List<?> values
        && values.size() == 3
        && values.get(0) instanceof Number x
        && values.get(1) instanceof Number y
        && values.get(2) instanceof Number z) {
      target = new Vector(x.doubleValue(), y.doubleValue(), z.doubleValue());
    } else if (position != null) {
      e.setCancelled(true);
      return;
    }

    if (target != null) {
      if (!Double.isFinite(target.getX())
          || !Double.isFinite(target.getY())
          || !Double.isFinite(target.getZ())) {
        e.setCancelled(true);
        return;
      }
      portal.setTag("portableForceLocation", List.of(target.getX(), target.getY(), target.getZ()));
    }
    portal.setTag("portableForceWorld", world);
    // Configure the search before the core looks for an existing link or loads the exit chunk.
    portal.setDestinationOverride((String) world, target);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent e) {
    CompletePortal complete = e.getCompletePortal();
    Object owner = complete.getTag("soloUse");
    if (PortableLimits.expired(complete, System.currentTimeMillis())
        || (owner != null && !e.getEntity().getUniqueId().toString().equals(owner))) {
      e.setCancelled(true);
      return;
    }
    // The world can unload while the entity waits out the teleport delay.
    if (complete.getTag("portableForceWorld") instanceof String name
        && Bukkit.getWorld(name) == null) {
      e.setCancelled(true);
      if (e.getEntity() instanceof Player player) {
        player.sendMessage("§7[§cDimensions§7] §cThe destination world is unavailable.");
      }
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postPortalUse(CustomPortalUseEvent e) {
    if (!(e.getEntity() instanceof Player)) return;
    CompletePortal complete = e.getCompletePortal();
    Object obj = complete.getTag("soloUse");
    if (obj != null) {
      e.onUseResult(
          success -> {
            // Limited Uses may already have closed this entrance on the same use.
            if (success && !complete.isBroken())
              Dimensions.getCompletePortalManager()
                  .removePortal(complete, CustomPortalDestroyCause.PLUGIN, null);
          });
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postPortalDestroy(CustomPortalBreakEvent e) {
    CompletePortal complete = e.getCompletePortal();
    if (!(complete.getTag("restoreBlocks") instanceof List<?> changes)) return;
    var manager = Dimensions.getCompletePortalManager();
    World world = complete.getWorld();

    // The break event precedes destroy(), which may itself be queued on the portal's region.
    DimensionsScheduler.runDelayed(
        Dimensions.getInstance(),
        complete.getCenter(),
        () -> {
          if (!e.isCancelled()
              && manager == Dimensions.getCompletePortalManager()
              && Bukkit.getWorld(world.getName()) == world
              && manager.getCompletePortal(complete.getCenter(), false, false) == null) {
            PortalBlockSnapshot.restore(world, changes, manager);
          }
        },
        2);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {}

  public void buildPortal(
      CustomPortal portal,
      Player target,
      Location loc,
      boolean zAxis,
      int width,
      int height,
      boolean isPublic,
      int time,
      List<String> timeEffects,
      int maxUses,
      Location forceLocation,
      String forceWorld) {

    // Keep the public API's half-width and vertical span convention.
    buildSizedPortal(
        portal,
        target,
        loc,
        zAxis,
        width * 2,
        height + 1,
        isPublic,
        time,
        timeEffects,
        maxUses,
        forceLocation,
        forceWorld);
  }

  void buildSizedPortal(
      CustomPortal portal,
      Player target,
      Location loc,
      boolean zAxis,
      int fullWidth,
      int fullHeight,
      boolean isPublic,
      int time,
      List<String> timeEffects,
      int maxUses,
      Location forceLocation,
      String forceWorld) {
    int width = fullWidth / 2;
    int height = fullHeight - 1;
    boolean horizontal = getOption(portal, "horizontalPortal") != null;
    Location min =
        loc.clone().add(horizontal || !zAxis ? -width : 0, 0, horizontal || zAxis ? -width : 0);
    Location max =
        min.clone()
            .add(
                horizontal || !zAxis ? fullWidth - 1 : 0,
                horizontal ? 0 : height,
                horizontal || zAxis ? fullWidth - 1 : 0);

    World world = loc.getWorld();

    PortalGeometry geom =
        PortalGeometry.getPortalGeometry(portal).createGeometry(min.toVector(), max.toVector());
    PortalBlockSnapshot snapshot = PortalBlockSnapshot.capture(world, geom);
    if (snapshot == null) {
      target.sendMessage(
          "§7[§cDimensions§7] §cCannot build here. Check the world height and move any blocks with"
              + " stored data.");
      return;
    }

    var manager = Dimensions.getCompletePortalManager();
    if (snapshot.overlapsPortal(manager)) {
      target.sendMessage("§7[§cDimensions§7] §cAnother portal is already using this space.");
      return;
    }
    CompletePortal tempPortal = new CompletePortal(portal, world, geom);

    boolean keepRestore = false;

    if (!isPublic) {
      tempPortal.setTag("soloUse", target.getUniqueId().toString());
      keepRestore = true;
    }

    if (time > 0 || maxUses > 0) {
      PortableLimits.save(tempPortal, maxUses, time, timeEffects, System.currentTimeMillis());
      keepRestore = true;
    }

    if (forceLocation != null) {
      tempPortal.setTag(
          "portableForceLocation",
          List.of(forceLocation.getX(), forceLocation.getY(), forceLocation.getZ()));
    }
    if (forceWorld != null) tempPortal.setTag("portableForceWorld", forceWorld);

    try {
      geom.buildEntrance(min, world, portal);
    } catch (RuntimeException failure) {
      PortalBlockSnapshot.restore(world, snapshot.changes(), manager);
      throw failure;
    }
    var changes = snapshot.changes();
    if (keepRestore) tempPortal.setTag("restoreBlocks", changes);

    CompletePortal created;
    try {
      created = manager.createNew(tempPortal, target, CustomPortalIgniteCause.PLUGIN, null);
    } catch (RuntimeException failure) {
      try {
        if (manager.getCompletePortal(tempPortal.getCenter(), false, false) == null)
          PortalBlockSnapshot.restore(world, changes, manager);
      } catch (RuntimeException cleanup) {
        if (cleanup != failure) failure.addSuppressed(cleanup);
      }
      throw failure;
    }
    if (created == null) {
      // A listener may have registered a replacement before rejecting this attempt.
      if (manager.getCompletePortal(tempPortal.getCenter(), false, false) == null)
        PortalBlockSnapshot.restore(world, changes, manager);
    } else if (keepRestore && created != tempPortal) {
      created.setTag("restoreBlocks", changes);
    }
  }
}
