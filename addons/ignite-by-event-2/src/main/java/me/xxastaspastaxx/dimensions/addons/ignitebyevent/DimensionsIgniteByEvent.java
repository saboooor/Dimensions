package me.xxastaspastaxx.dimensions.addons.ignitebyevent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

public class DimensionsIgniteByEvent extends DimensionsAddon {

  private final Map<CustomPortal, List<HandledIgniteEvents>> handlers = new LinkedHashMap<>();
  private ListenerHandler handler;

  public DimensionsIgniteByEvent() {
    super(
        "DimensionsIgniteByEventAddon",
        "4.0.0-BETA",
        "Ignite portals without lighter items",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    handler = new ListenerHandler(pl, this);
  }

  @Override
  public synchronized void onDisable() {
    if (handler != null) handler.close();
    handler = null;
    handlers.clear();
  }

  @Override
  public synchronized void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    handlers.remove(portal);
    if (!PortalConfiguration.flag(portalConfig, "Addon.IgniteByEvent.Enable", false)) return;

    var drops = portalConfig.getStringList("Addon.IgniteByEvent.Events.DropItem");
    var deaths = portalConfig.getStringList("Addon.IgniteByEvent.Events.EntityDeath");
    var triggers = new ArrayList<HandledIgniteEvents>(2);
    if (!drops.isEmpty()) triggers.add(new DropItem(portal, drops));
    if (!deaths.isEmpty()) triggers.add(new EntityDeath(portal, deaths));
    if (!triggers.isEmpty()) handlers.put(portal, triggers);
  }

  public synchronized List<HandledIgniteEvents> getHandler(Class<?> cl) {
    var matches = new ArrayList<HandledIgniteEvents>();
    for (var triggers : handlers.values()) {
      for (var trigger : triggers) {
        if (cl.isInstance(trigger)) matches.add(trigger);
      }
    }
    return matches;
  }
}
