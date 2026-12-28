package me.xxastaspastaxx.dimensions.addons.hubworld;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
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
import org.bukkit.plugin.Plugin;

public class DimensionsHubWorld extends DimensionsAddon implements Listener {

  private HashMap<CustomPortal, YamlConfiguration> configs =
      new HashMap<CustomPortal, YamlConfiguration>();

  private Plugin pl;

  public DimensionsHubWorld() {
    super("DimensionsHubWorldAddon", "4.0.0", "Set a portal hub", DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions main) {
    this.pl = main;

    Dimensions.getCommandManager()
        .registerCommand(
            new AddHubPortalCommand(
                "addHub",
                "",
                new String[0],
                "Add a portal to the list of hub portals",
                "",
                true,
                this));

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {

    CompletePortal complete = e.getCompletePortal();
    Object hubWorldName = getOption(complete, "hubWorld");
    if (hubWorldName == null) return;

    World hubWorld = Bukkit.getWorld((String) hubWorldName);

    if (complete.getWorld().equals(hubWorld)
        && !Dimensions.getCompletePortalManager()
            .getCompletePortals(complete.getCustomPortal(), hubWorld)
            .isEmpty()) e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public synchronized void postPortalBreak(CustomPortalBreakEvent event) {
    CompletePortal old = event.getCompletePortal();
    if (old.getTag("hubDummy") == null) return;
    var remaining = availableHubs(old);
    remaining.remove(old);
    old.setTag("hubDummy", null);
    if (remaining.isEmpty()) return;
    CompletePortal next = returnStore(remaining);
    old.getTags()
        .forEach(
            (key, value) -> {
              if (key.startsWith("HUBRETURN-")) next.setTag(key, value);
            });
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent event) {
    CompletePortal origin = event.getCompletePortal();
    Object worldName = getOption(origin, "hubWorld");
    if (worldName == null && getOption(origin, "hubPortals") == null) return;
    if (!(event.getEntity() instanceof Player player)) {
      event.setCancelled(true);
      return;
    }

    List<CompletePortal> hubs;
    CompletePortal store;
    if (worldName instanceof String name) {
      World world = Bukkit.getWorld(name);
      hubs =
          world == null
              ? List.of()
              : Dimensions.getCompletePortalManager()
                  .getCompletePortals(origin.getCustomPortal(), world);
      if (hubs.size() != 1) {
        event.setCancelled(true);
        return;
      }
      store = hubs.getFirst();
    } else {
      hubs = availableHubs(origin);
      if (hubs.isEmpty()) {
        event.setCancelled(true);
        return;
      }
      store = returnStore(hubs);
    }

    String key = "HUBRETURN-" + player.getUniqueId();
    boolean returning = hubs.contains(origin);
    Object previous = store.getTag(key);
    CompletePortal target;
    if (returning) {
      target = resolve(previous, origin.getCustomPortal());
      if (target == null || hubs.contains(target)) {
        event.setCancelled(true);
        return;
      }
    } else {
      target =
          "firstToLast".equals(getOption(origin, "hubPortalsMode"))
              ? hubs.getFirst()
              : hubs.get(ThreadLocalRandom.current().nextInt(hubs.size()));
    }
    // A hub is shared. Even if it happened to be the preview, it is not a permanent pair.
    event.setDestinationPortal(target, false);
    event.onTeleportResult(
        success -> {
          if (!success || event.getDestinationPortal() != target) return;
          synchronized (this) {
            // The hub holding the return records can break while another hub is loading.
            CompletePortal current = store;
            if (worldName == null && store.getTag("hubDummy") == null) {
              var remaining = availableHubs(origin);
              remaining.remove(store);
              if (remaining.isEmpty()) return;
              current = returnStore(remaining);
            }
            if (!returning)
              current.setTag(key, DimensionsUtils.locationToString(origin.getCenter(), ","));
            else if (previous.equals(current.getTag(key))) current.setTag(key, null);
          }
        });
  }

  private static ArrayList<CompletePortal> availableHubs(CompletePortal origin) {
    var hubs = new ArrayList<CompletePortal>();
    if (getOption(origin, "hubPortals") instanceof List<?> entries) {
      for (Object entry : entries) {
        CompletePortal hub = resolve(entry, origin.getCustomPortal());
        if (hub != null && !hubs.contains(hub)) hubs.add(hub);
      }
    }
    return hubs;
  }

  // Resolve at use time so worlds can load after the portal definitions.
  private static CompletePortal resolve(Object entry, CustomPortal type) {
    Location location;
    try {
      if (entry instanceof String text) {
        if (text.split(",", -1).length != 4) return null;
        location = DimensionsUtils.parseLocationFromString(text, ",");
      } else if (entry instanceof Location legacy) location = legacy;
      else return null;
      if (location.getWorld() == null) return null;
      location.checkFinite();
    } catch (IllegalArgumentException | IndexOutOfBoundsException invalid) {
      return null;
    }
    CompletePortal portal =
        Dimensions.getCompletePortalManager().getCompletePortal(location, false, false);
    return portal != null && portal.getCustomPortal() == type ? portal : null;
  }

  private synchronized CompletePortal returnStore(List<CompletePortal> hubs) {
    for (CompletePortal hub : hubs) if (hub.getTag("hubDummy") != null) return hub;
    var hub = hubs.getFirst();
    hub.setTag("hubDummy", true);
    return hub;
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    String worldName = portalConfig.getString("Addon.Hub.World", "false");
    List<String> hubPortals = portalConfig.getStringList("Addon.Hub.Portals.List");

    if (!worldName.equals("false")) {
      setOption(portal, "hubWorld", worldName);
    } else if (!hubPortals.isEmpty()) {
      setOption(portal, "hubPortals", List.copyOf(hubPortals));

      // random, firstToLast
      setOption(
          portal, "hubPortalsMode", portalConfig.getString("Addon.Hub.Portals.Mode", "random"));
    }
    configs.put(portal, portalConfig);
  }

  public YamlConfiguration getPortalConfig(CustomPortal portal) {
    return configs.get(portal);
  }
}
