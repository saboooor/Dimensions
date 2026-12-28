package me.xxastaspastaxx.dimensions.addons.dimensionsvelocity;

import com.google.inject.Inject;
import com.moandjiezana.toml.Toml;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.ChannelIdentifier;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import me.xxastaspastaxx.dimensions.addons.routing.PortalRoutes;
import org.slf4j.Logger;

@Plugin(
    id = "dimensionsvelocity",
    name = "Dimensions Velocity",
    version = "4.0.1",
    authors = {"astaspasta"})
public class DimensionsVelocity {

  private static final String CONFIG_VERSION = "1.0.0";

  public final ProxyServer server;
  public final Logger logger;
  public final Path dataDirectory;
  public ChannelIdentifier identifier;

  @Inject
  public DimensionsVelocity(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
    this.server = server;
    this.logger = logger;
    this.dataDirectory = dataDirectory;
    this.identifier = MinecraftChannelIdentifier.create("dimensions", "addons");
  }

  @Subscribe
  public void onProxyInitialization(ProxyInitializeEvent event) {
    server.getChannelRegistrar().register(identifier);

    try {
      makeConfig();

      Toml configuration = new Toml().read(dataDirectory.resolve("config.toml").toFile());
      if (!CONFIG_VERSION.equals(configuration.getString("config-version", CONFIG_VERSION))) {
        logger.warn("Unrecognized config-version. Keeping the existing portal routes.");
      }
      var routes =
          PortalRoutes.parse(
              configuration.getString("fallbackServer", "main"),
              configuration.getList("Portals"),
              logger::warn);
      server.getEventManager().register(this, new PortalManager(this, routes));
    } catch (IOException | RuntimeException e) {
      logger.error("Could not read DimensionsVelocity config.toml", e);
    }
  }

  public void makeConfig() throws IOException {
    Files.createDirectories(dataDirectory);
    var config = dataDirectory.resolve("config.toml");
    if (Files.notExists(config) || Files.size(config) == 0)
      Files.writeString(
          config,
          "config-version = \"" + CONFIG_VERSION + "\"\nfallbackServer = \"main\"\nPortals = []\n");
  }

  public File getDataFolder() {
    return dataDirectory.toFile();
  }
}
