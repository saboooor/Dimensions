package me.xxastaspastaxx.dimensions.addons.dimensionsbungee;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.addons.routing.PortalRoutes;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;

public class DimensionsBungee extends Plugin {

  private static final String CONFIG_VERSION = "1.0.0";

  @Override
  public void onEnable() {
    getProxy().registerChannel("dimensions:addons");

    try {
      makeConfig();
      Configuration configuration =
          ConfigurationProvider.getProvider(YamlConfiguration.class)
              .load(new File(getDataFolder(), "config.yml"));
      if (!CONFIG_VERSION.equals(configuration.getString("configVersion", CONFIG_VERSION))) {
        getLogger().warning("Unrecognized configVersion. Keeping the existing portal routes.");
      }
      var routes =
          PortalRoutes.parse(
              configuration.getString("fallbackServer", "main"),
              configuration.getList("Portals"),
              getLogger()::warning);
      getProxy().getPluginManager().registerListener(this, new PortalManager(this, routes));
    } catch (IOException | RuntimeException e) {
      getLogger().log(Level.SEVERE, "Could not read DimensionsBungee config.yml", e);
    }
  }

  @Override
  public void onDisable() {
    getProxy().unregisterChannel("dimensions:addons");
  }

  public void makeConfig() throws IOException {
    writeDefaults(getDataFolder().toPath());
  }

  static void writeDefaults(java.nio.file.Path directory) throws IOException {
    Files.createDirectories(directory);
    var config = directory.resolve("config.yml");
    if (Files.notExists(config) || Files.size(config) == 0)
      Files.writeString(
          config, "configVersion: \"" + CONFIG_VERSION + "\"\nfallbackServer: main\nPortals: []\n");
  }
}
