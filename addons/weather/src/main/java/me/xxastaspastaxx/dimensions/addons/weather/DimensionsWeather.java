package me.xxastaspastaxx.dimensions.addons.weather;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class DimensionsWeather extends DimensionsAddon implements Listener {

  public DimensionsWeather() {
    super(
        "DimensionsWeatherAddon",
        "4.0.0",
        "Weather controls portals",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions pl) {
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    if (e.getCause() != CustomPortalIgniteCause.LOAD_PORTAL)
      checkWeather(e.getCompletePortal(), e.getEntity(), e);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent e) {
    checkWeather(e.getCompletePortal(), e.getEntity(), e);
  }

  private void checkWeather(CompletePortal portal, Entity entity, Cancellable event) {
    if (!(getOption(portal, "weatherDisabled") instanceof String disabled)) return;
    World world = portal.getWorld();
    String current = world.isThundering() ? "THUNDER" : world.hasStorm() ? "RAIN" : "CLEAR";
    if (!disabled.contains(current)) return;
    event.setCancelled(true);
    if (entity instanceof Player
        && getOption(portal, "weatherDenyMessage") instanceof String message)
      entity.sendMessage(message);
  }

  @Override
  public void registerPortal(YamlConfiguration config, CustomPortal portal) {
    Object raw = config.get("Addon.Weather.Disabled", "none");
    var conditions = new LinkedHashSet<String>();
    for (Object entry : raw instanceof List<?> values ? values : List.of(raw)) {
      if (!(entry instanceof String text))
        throw new IllegalArgumentException("Addon.Weather.Disabled requires weather names");
      for (String token : text.toUpperCase(Locale.ROOT).split("[\\s,;|]+")) {
        switch (token) {
          case "", "NONE" -> {}
          case "RAIN", "THUNDER", "CLEAR" -> conditions.add(token);
          default ->
              throw new IllegalArgumentException(
                  "Unknown Addon.Weather.Disabled condition " + token);
        }
      }
    }
    // Keep the string option available to other add-ons. Only complete weather names reach it.
    setOption(
        portal, "weatherDisabled", conditions.isEmpty() ? null : String.join(",", conditions));
    setOption(
        portal,
        "weatherDenyMessage",
        conditions.isEmpty()
            ? null
            : config
                .getString(
                    "Addon.Weather.DenyMessage", "You cannot use this portal in this weather.")
                .replace("&", "§"));
  }
}
