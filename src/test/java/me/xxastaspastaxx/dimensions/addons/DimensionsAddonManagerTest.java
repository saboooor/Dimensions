package me.xxastaspastaxx.dimensions.addons;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommand;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommandManager;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredListener;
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
    HandlerList.unregisterAll(plugin);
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
    var manager = new DimensionsAddonManager(plugin);
    assertTrue(manager.getAddons().isEmpty());
    assertDoesNotThrow(manager::onDisable);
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
    manager.onDisable();
  }

  @Test
  void onlyFinalShutdownClosesTheAddonJarEvenAfterFailedCleanup() throws Exception {
    var jar = Files.createDirectory(directory.resolve("Addons")).resolve("fixture.jar");
    try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
      out.putNextEntry(new JarEntry("addon-data.txt"));
      out.write(42);
      out.closeEntry();
    }
    var manager = new DimensionsAddonManager(plugin);
    var field = DimensionsAddonManager.class.getDeclaredField("addonLoader");
    field.setAccessible(true);
    var loader = (URLClassLoader) field.get(manager);
    var addon = mock(DimensionsAddon.class);
    manager.getAddons().add(addon);
    manager.enableAddons();
    manager.unloadAll();
    try (var input = loader.getResourceAsStream("addon-data.txt")) {
      assertNotNull(input);
      assertEquals(42, input.read());
    }

    manager.enableAddons();
    doThrow(new IllegalStateException("cleanup")).when(addon).onDisable();
    manager.onDisable();
    assertNull(loader.findResource("addon-data.txt"));
    assertDoesNotThrow(manager::onDisable);
    verify(addon, times(2)).onDisable();
    Files.delete(jar);
  }

  private final HandlerList events = new HandlerList();

  private Listener register() {
    var listener = mock(Listener.class);
    events.register(
        new RegisteredListener(
            listener, (ignored, event) -> {}, EventPriority.NORMAL, plugin, false));
    return listener;
  }

  @Test
  void enableAndPortalRegistrationRespectPriorityWithoutReorderingTies() {
    var manager = new DimensionsAddonManager(plugin);
    var first = mock(DimensionsAddon.class);
    var second = mock(DimensionsAddon.class);
    var world = mock(DimensionsAddon.class);
    var geometry = mock(DimensionsAddon.class);
    when(geometry.getAddonPriority()).thenReturn(DimensionsAddonPriority.LOW);
    when(first.getAddonPriority()).thenReturn(DimensionsAddonPriority.NORMAL);
    when(world.getAddonPriority()).thenReturn(DimensionsAddonPriority.HIGHEST);
    // Older providers can report null. Treat them like other normal-priority providers.
    manager.getAddons().addAll(List.of(geometry, first, second, world));
    var expected = List.of(world, first, second, geometry);
    var sequence = inOrder(world, first, second, geometry);
    for (int i = 0; i < 2; i++) {
      manager.enableAddons();
      assertEquals(expected, manager.getAddons());
      for (var addon : expected) sequence.verify(addon).onEnable(plugin);
      manager.unloadAll();
    }
    manager.onDisable();
  }

  @Test
  void oneIncompatiblePriorityCannotStopOtherProviders() {
    var manager = new DimensionsAddonManager(plugin);
    var bad = mock(DimensionsAddon.class);
    var good = mock(DimensionsAddon.class);
    when(bad.getAddonPriority()).thenThrow(new NoClassDefFoundError("incompatible add-on"));
    manager.getAddons().addAll(List.of(bad, good));
    manager.enableAddons();
    verify(good).onEnable(plugin);
    verify(bad, never()).onEnable(plugin);
    assertEquals(List.of(good), manager.getAddons());
    verify(log).log(eq(Level.WARNING), anyString(), any(NoClassDefFoundError.class));
    manager.onDisable();
  }

  @Test
  void unloadingOneProviderKeepsOtherListenersAndCommands() {
    var manager = new DimensionsAddonManager(plugin);
    var first = mock(DimensionsAddon.class);
    var second = mock(DimensionsAddon.class);
    manager.getAddons().addAll(List.of(first, second));
    var core = register();
    var commands = mock(DimensionsCommandManager.class);
    var ownCommand = mock(DimensionsCommand.class);
    var otherCommand = mock(DimensionsCommand.class);
    var active = new ArrayList<DimensionsCommand>();
    when(commands.getAdminCommands()).thenAnswer(call -> new ArrayList<>(active));
    doAnswer(
            call -> {
              register();
              active.add(ownCommand);
              return null;
            })
        .when(first)
        .onEnable(plugin);
    doAnswer(
            call -> {
              register();
              active.add(otherCommand);
              return null;
            })
        .when(second)
        .onEnable(plugin);
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCommandManager).thenReturn(commands);
      manager.enableAddons();
      var other = events.getRegisteredListeners()[2].getListener();
      assertTrue(manager.unload(first));
      assertEquals(
          List.of(core, other),
          HandlerList.getRegisteredListeners(plugin).stream()
              .map(RegisteredListener::getListener)
              .toList());
      verify(commands).unregisterCommand(ownCommand);
      verify(commands, never()).unregisterCommand(otherCommand);
      assertFalse(manager.unload(first));
      manager.unloadAll();
      verify(first).onDisable();
      verify(second).onDisable();
      verify(commands).unregisterCommand(otherCommand);
      assertEquals(1, events.getRegisteredListeners().length);
    }
  }

  @Test
  void failedEnableAndDisableDoNotStrandRegistrationsOrSkipHealthyProviders() {
    var manager = new DimensionsAddonManager(plugin);
    var bad = mock(DimensionsAddon.class);
    var good = mock(DimensionsAddon.class);
    manager.getAddons().addAll(List.of(bad, good));
    doAnswer(
            call -> {
              register();
              throw new NoClassDefFoundError("dependency");
            })
        .when(bad)
        .onEnable(plugin);
    doThrow(new IllegalStateException("cleanup")).when(bad).onDisable();
    manager.enableAddons();
    assertEquals(List.of(good), manager.getAddons());
    var beforeUnload = manager.getActiveAddons();
    assertEquals(List.of(good), beforeUnload);
    assertEquals(0, events.getRegisteredListeners().length);
    verify(good).onEnable(plugin);
    verify(bad).onDisable();
    manager.unloadAll();
    assertTrue(manager.getActiveAddons().isEmpty());
    assertEquals(List.of(good), beforeUnload);
    verify(good).onDisable();
    manager.enableAddons();
    assertEquals(List.of(good), manager.getActiveAddons());
    verify(good, times(2)).onEnable(plugin);
    manager.onDisable();
    verify(good, times(2)).onDisable();
  }
}
