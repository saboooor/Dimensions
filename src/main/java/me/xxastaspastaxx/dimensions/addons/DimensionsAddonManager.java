package me.xxastaspastaxx.dimensions.addons;

import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsDebbuger;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommand;
import me.xxastaspastaxx.dimensions.settings.Oogabooga;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;

/** Loads and enables all the Dimensions addons */
public class DimensionsAddonManager {

  private final Dimensions pl;
  private URLClassLoader addonLoader;
  private final ArrayList<DimensionsAddon> loadedAddons = new ArrayList<>();
  private final Map<DimensionsAddon, Registrations> active =
      Collections.synchronizedMap(new IdentityHashMap<>());

  /**
   * Constructor of the Addon manager. Creates the directory containing the addons and loads all the
   * addons using ServiceLoader
   *
   * @param pl The instance of the plugin
   */
  public DimensionsAddonManager(Dimensions pl) {
    this.pl = pl;

    File dir = new File(pl.getDataFolder(), "Addons");
    if (!dir.exists()) dir.mkdirs();
    File[] jars = dir.listFiles(file -> file.isFile() && file.getName().endsWith(".jar"));
    if (jars == null) {
      pl.getLogger().warning("Cannot read addon directory " + dir + ". No addons will be loaded.");
      return;
    }

    ArrayList<URL> urls = new ArrayList<>();
    for (File file : jars) {
      try {
        urls.add(file.toURI().toURL());
      } catch (MalformedURLException e) {
        pl.getLogger().log(Level.WARNING, "Invalid addon path " + file, e);
      }
    }
    addonLoader =
        URLClassLoader.newInstance(urls.toArray(URL[]::new), Dimensions.class.getClassLoader());
    var loader = ServiceLoader.load(DimensionsAddon.class, addonLoader);

    Iterator<DimensionsAddon> iter = loader.iterator();
    while (iter.hasNext()) {
      DimensionsAddon addon = null;
      try {
        addon = iter.next();
        if (Oogabooga.oogabooga()) {
          String name = addon.getName();
          if (!name.equals("DimensionsWorldGuardFlagsAddon")
              && !name.equals("PatreonCosmetics")
              && !name.equals("DimensionsHorizontalPortalsAddon")
              && !name.equals("DimensionsForceLink")) {
            DimensionsDebbuger.MEDIUM.print(
                "The plugin is running in "
                    + Oogabooga.boogaooga()
                    + " mode, addon "
                    + name
                    + " will not be loaded, in order to use this addon, please purchase the"
                    + " plugin.");
            continue;
          }
        }
        if (!addon.getVersion().contentEquals(pl.getPluginMeta().getVersion()))
          DimensionsDebbuger.MEDIUM.print(
              "Warning: "
                  + addon.getName()
                  + " is made for plugin version: "
                  + addon.getVersion()
                  + " but the plugin version is: "
                  + pl.getPluginMeta().getVersion()
                  + ". This is usually fine, unless there is an update for that addon, some"
                  + " features may not work as intended.");
        if (addon.onLoad(pl)) {
          DimensionsDebbuger.MEDIUM.print(
              "Loaded addon: " + addon.getName() + " v" + addon.getVersion());
          loadedAddons.add(addon);
        } else {
          DimensionsDebbuger.MEDIUM.print(
              "Failed to load addon: " + addon.getName() + " v" + addon.getVersion());
        }
      } catch (ServiceConfigurationError | LinkageError | RuntimeException error) {
        // ServiceLoader can fail before returning an instance. Its message is not a stable format.
        String provider = addon == null ? "provider in " + dir : addon.getClass().getName();
        pl.getLogger().log(Level.WARNING, "Could not load addon " + provider, error);
      }
    }
  }

  // Bukkit registers every addon under the same plugin. Track the actual listener and command
  // instances installed during each enable, including helper objects created by an addon.
  private record Registrations(Set<Listener> listeners, Set<DimensionsCommand> commands) {
    static Registrations capture(Dimensions plugin) {
      Set<Listener> listeners = Collections.newSetFromMap(new IdentityHashMap<>());
      for (var registration : HandlerList.getRegisteredListeners(plugin)) {
        listeners.add(registration.getListener());
      }
      Set<DimensionsCommand> commands = Collections.newSetFromMap(new IdentityHashMap<>());
      var manager = Dimensions.getCommandManager();
      if (manager != null) {
        commands.addAll(manager.getCommands());
        commands.addAll(manager.getAdminCommands());
      }
      return new Registrations(listeners, commands);
    }

    void exclude(Registrations previous) {
      listeners.removeAll(previous.listeners);
      commands.removeAll(previous.commands);
    }

    void unregister() {
      listeners.forEach(HandlerList::unregisterAll);
      var manager = Dimensions.getCommandManager();
      if (manager != null) commands.forEach(manager::unregisterCommand);
    }
  }

  private void orderProviders() {
    // Read each provider once, outside the comparator, so a broken dependency only affects
    // its own add-on. The enum runs from HIGHEST to LOWEST and List.sort preserves ties.
    var priorities = new IdentityHashMap<DimensionsAddon, DimensionsAddonPriority>();
    for (var iter = loadedAddons.iterator(); iter.hasNext(); ) {
      var addon = iter.next();
      try {
        priorities.put(
            addon,
            Objects.requireNonNullElse(addon.getAddonPriority(), DimensionsAddonPriority.NORMAL));
      } catch (RuntimeException | LinkageError | ServiceConfigurationError error) {
        pl.getLogger()
            .log(
                Level.WARNING,
                "Could not determine priority for " + addon.getClass().getName(),
                error);
        disable(addon);
        iter.remove();
      }
    }
    loadedAddons.sort(Comparator.comparing(priorities::get));
  }

  /** Enable all the addons */
  public void enableAddons() {
    orderProviders();
    for (var iter = loadedAddons.iterator(); iter.hasNext(); ) {
      DimensionsAddon addon = iter.next();
      if (active.containsKey(addon)) continue;
      var previous = Registrations.capture(pl);
      boolean enabled = false;
      try {
        DimensionsDebbuger.MEDIUM.print(
            "Enabling addon: " + addon.getName() + " v" + addon.getVersion());
        addon.onEnable(pl);
        enabled = true;
      } catch (RuntimeException | LinkageError | ServiceConfigurationError error) {
        pl.getLogger()
            .log(Level.WARNING, "Could not enable addon " + addon.getClass().getName(), error);
      }
      var installed = Registrations.capture(pl);
      installed.exclude(previous);
      if (enabled) active.put(addon, installed);
      else {
        disable(addon, installed);
        iter.remove();
      }
    }
  }

  /**
   * Get the instance of the addon from the addon's name if loaded
   *
   * @param addonName the name of the addon
   * @return the instance of the addon or null
   */
  public DimensionsAddon getAddonByName(String addonName) {
    for (DimensionsAddon addon : loadedAddons) {
      if (addon.getName().contentEquals(addonName)) return addon;
    }
    return null;
  }

  /**
   * Get the list of the loaded addons
   *
   * @return List of DimensionsAddon
   */
  public ArrayList<DimensionsAddon> getAddons() {
    return loadedAddons;
  }

  /** Snapshot of successfully enabled providers. Discovered providers may be inactive on reload. */
  public List<DimensionsAddon> getActiveAddons() {
    synchronized (active) {
      return List.copyOf(active.keySet());
    }
  }

  /** Final plugin shutdown. A configuration reload uses unloadAll and reuses the same providers. */
  public void onDisable() {
    try {
      unloadAll();
    } finally {
      if (addonLoader != null) {
        try {
          addonLoader.close();
        } catch (IOException error) {
          pl.getLogger().log(Level.WARNING, "Could not close add-on JARs", error);
        } finally {
          addonLoader = null;
        }
      }
    }
  }

  /** Release all registrations, keeping the providers available for the next reload. */
  public void unloadAll() {
    for (DimensionsAddon addon : new ArrayList<>(loadedAddons)) disable(addon);
    DimensionsAddon.resetOptions();
  }

  /** Unload one addon without unregistering core listeners or other addons. */
  public boolean unload(DimensionsAddon addon) {
    if (!loadedAddons.remove(addon)) return false;
    return disable(addon);
  }

  private boolean disable(DimensionsAddon addon) {
    return disable(addon, active.remove(addon));
  }

  private boolean disable(DimensionsAddon addon, Registrations registrations) {
    if (registrations == null) return false;
    try {
      addon.onDisable();
      return true;
    } catch (RuntimeException | LinkageError | ServiceConfigurationError error) {
      pl.getLogger()
          .log(Level.WARNING, "Could not disable addon " + addon.getClass().getName(), error);
      return false;
    } finally {
      registrations.unregister();
    }
  }
}
