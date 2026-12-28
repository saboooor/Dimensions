package me.xxastaspastaxx.dimensions.addons.dimensionsvelocity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.moandjiezana.toml.Toml;
import com.velocitypowered.api.event.EventManager;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.ChannelRegistrar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;

class VelocityConfigurationTest {
  @Test
  void anEmptyFirstRunAndAMissingListBothRegisterTheListener(@TempDir Path directory)
      throws IOException {
    var server = mock(ProxyServer.class);
    var events = mock(EventManager.class);
    when(server.getChannelRegistrar()).thenReturn(mock(ChannelRegistrar.class));
    when(server.getEventManager()).thenReturn(events);
    var plugin = new DimensionsVelocity(server, mock(Logger.class), directory);
    var file = Files.createFile(directory.resolve("config.toml"));
    plugin.onProxyInitialization(null);
    var config = new Toml().read(file.toFile());
    assertEquals("main", config.getString("fallbackServer"));
    assertEquals(List.of(), config.getList("Portals"));
    String existing = "fallbackServer = \"hub\"\n";
    Files.writeString(file, existing);
    plugin.onProxyInitialization(null);
    assertEquals(existing, Files.readString(file));
    verify(events, times(2)).register(eq(plugin), any(PortalManager.class));
  }
}
