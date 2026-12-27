package me.xxastaspastaxx.dimensions.addons;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ServiceConfigurationError;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DimensionsAddonManagerTest {
  private final Dimensions plugin = mock(Dimensions.class, RETURNS_DEEP_STUBS);
  private final Logger log = mock(Logger.class);
  private final int debugLevel = DimensionsSettings.debugLevel;
  @TempDir Path directory;

  @BeforeEach
  void setUp() {
    DimensionsSettings.debugLevel = 0;
    when(plugin.getLogger()).thenReturn(log);
    when(plugin.getPluginMeta().getVersion()).thenReturn("1");
    when(plugin.getDataFolder()).thenReturn(directory.toFile());
  }

  @AfterEach
  void tearDown() {
    DimensionsSettings.debugLevel = debugLevel;
  }

  public static class Working extends DimensionsAddon {
    public Working() {
      super("DimensionsForceLink", "1", "Test provider", DimensionsAddonPriority.NORMAL);
    }
  }

  public static class Broken extends Working {
    @Override
    public boolean onLoad(Dimensions plugin) {
      throw new NoClassDefFoundError("Missing dependency");
    }
  }

  @Test
  void invalidAddonDirectoryIsReportedWithoutAbortingStartup() throws Exception {
    Files.createFile(directory.resolve("Addons"));
    assertTrue(new DimensionsAddonManager(plugin).getAddons().isEmpty());
    verify(log).warning(contains("Addons"));
  }

  @Test
  void missingProvidersAndIncompatibleDependenciesDoNotPreventLaterLoads() throws Exception {
    var descriptor =
        String.join("\n", "missing.Provider", Broken.class.getName(), Working.class.getName());
    var jar = Files.createDirectory(directory.resolve("Addons")).resolve("fixture.jar");
    try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
      out.putNextEntry(new JarEntry("META-INF/services/" + DimensionsAddon.class.getName()));
      out.write(descriptor.getBytes(StandardCharsets.UTF_8));
      out.closeEntry();
    }
    var manager = new DimensionsAddonManager(plugin);
    assertEquals(1, manager.getAddons().size());
    assertEquals(Working.class, manager.getAddons().getFirst().getClass());
    verify(log).log(eq(Level.WARNING), anyString(), any(ServiceConfigurationError.class));
    verify(log)
        .log(eq(Level.WARNING), contains(Broken.class.getName()), any(NoClassDefFoundError.class));
  }
}
