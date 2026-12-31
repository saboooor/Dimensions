package me.xxastaspastaxx.dimensions.addons;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.configuration.file.YamlConfiguration;

/** The abstract class that is parent to all the addons that are being loaded by Dimensions */
public abstract class DimensionsAddon {

  private String addonName;
  private String pluginVersion;
  private String addonDescription;
  private DimensionsAddonPriority addonPriority = DimensionsAddonPriority.NORMAL;

  // Temporary portals can be discarded before ignition. Options must not keep them alive.
  private static final Map<CompletePortal, Map<String, Object>> addonOptionsOverride =
      new WeakHashMap<>();
  private static final Map<CustomPortal, Map<String, Object>> addonOptions = new WeakHashMap<>();

  /**
   * Constructor of DimensionsAddon
   *
   * @param addonName The name of the addon
   * @param pluginVersion The minimum version of the plugin the addon is made for
   * @param addonDescription A short description of the addon
   * @param addonPriority Priority to enable the addon
   */
  public DimensionsAddon(
      String addonName,
      String pluginVersion,
      String addonDescription,
      DimensionsAddonPriority addonPriority) {
    this.addonName = addonName;
    this.pluginVersion = pluginVersion;
    this.addonDescription = addonDescription;
    this.addonPriority = addonPriority;
  }

  /**
   * Get the name of the addon
   *
   * @return the name of the addon
   */
  public String getName() {
    return addonName;
  }

  /**
   * Get the version of the addon
   *
   * @return the version of the addon
   */
  public String getVersion() {
    return pluginVersion;
  }

  /**
   * Get the description of the addon
   *
   * @return the description of the addon
   */
  public String getDescription() {
    return addonDescription;
  }

  /**
   * Get the priority of the addon
   *
   * @return the priority of the addon
   */
  public DimensionsAddonPriority getAddonPriority() {
    return addonPriority;
  }

  /**
   * Store an Object with a String key for all portals that are the given CustomPortal
   *
   * @param portal the CustomPortal that contains the option
   * @param key the key to store and access the value
   * @param value the value to be stored
   */
  public static void setOption(CustomPortal portal, String key, Object value) {
    setOption(addonOptions, portal, key, value);
  }

  /**
   * Store an Object with a String key for this specific portal
   *
   * @param complete the portal that contains the option
   * @param key the key to store and access the value
   * @param value the value to be stored
   */
  public static void setOption(CompletePortal complete, String key, Object value) {
    setOption(addonOptionsOverride, complete, key, value);
  }

  private static <T> void setOption(
      Map<T, Map<String, Object>> table, T portal, String key, Object value) {
    synchronized (table) {
      if (value != null) {
        table.computeIfAbsent(portal, ignored -> new HashMap<>()).put(key, value);
        return;
      }
      Map<String, Object> options = table.get(portal);
      if (options == null) return;
      options.remove(key);
      if (options.isEmpty()) table.remove(portal);
    }
  }

  private static <T> Object getOption(Map<T, Map<String, Object>> table, T portal, String key) {
    synchronized (table) {
      Map<String, Object> options = table.get(portal);
      return options == null ? null : options.get(key);
    }
  }

  /**
   * Get the option for the portal. If the portal does not contain the key, then we check the type
   * of the portal for the given key
   *
   * @param complete the portal to get the option for
   * @param key the key to access the value
   * @return
   */
  public static Object getOption(CompletePortal complete, String key) {
    Object override = getOption(addonOptionsOverride, complete, key);
    if (override == null) return getOption(complete.getCustomPortal(), key);
    return "NULL".equals(override) ? null : override;
  }

  /**
   * Get the option for the type of the portal for the given key
   *
   * @param CustomPortal to get the option for
   * @param key the key to access the value
   * @return
   */
  public static Object getOption(CustomPortal portal, String key) {
    return getOption(addonOptions, portal, key);
  }

  // Functions to override
  /**
   * Run when loading the addon
   *
   * @param pl the instance of the Dimensions plugin
   * @return true if the addon was loaded without any missing dependencies
   */
  public boolean onLoad(Dimensions pl) {
    return true;
  }

  /**
   * Run when the addon is being enabled
   *
   * @param pl the instance of the Dimensions plugin
   */
  public void onEnable(Dimensions pl) {}

  /** Run when disabling the addon */
  public void onDisable() {}

  /**
   * Release per-portal tasks and references when a world unloads. This runs on the global scheduler
   * after the portal has been detached. Its world is no longer usable. The surviving partner, if
   * any, is already unlinked. A returning frame gets a new LOAD_PORTAL ignition.
   */
  public void onPortalUnload(CompletePortal portal, CompletePortal survivingPartner) {}

  /**
   * This function provides the portal config file for each portal that is being loaded and addons
   * can get data from it.
   *
   * @param portalConfig the YamlConfiguration for the portal loading
   * @param portal the portal loading
   */
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {}

  /**
   * This runs when we reload the plugin <b>AFTER</b> all the addons have been disabled in order to
   * reset all the data
   */
  public static void resetOptions() {
    synchronized (addonOptions) {
      addonOptions.clear();
    }
    synchronized (addonOptionsOverride) {
      addonOptionsOverride.clear();
    }
    PortalGeometry.resetCustomGeometries();
  }
}
