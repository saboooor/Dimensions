package me.xxastaspastaxx.dimensions.settings;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalLoader;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.listener.PortalListener;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class WorldSettingsLoadTest {
  private final Dimensions plugin = mock(Dimensions.class);
  private final YamlConfiguration config = new YamlConfiguration();
  private final Map<String, World> worlds = new LinkedHashMap<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private PortalListener listener;

  @BeforeEach
  void setUp() {
    when(plugin.getConfig()).thenReturn(config);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    when(plugin.isEnabled()).thenReturn(true);
    bukkit = mockStatic(Bukkit.class);
    bukkit.when(Bukkit::getWorlds).thenAnswer(call -> List.copyOf(worlds.values()));
    bukkit
        .when(() -> Bukkit.getWorld(anyString()))
        .thenAnswer(call -> worlds.get(call.<String>getArgument(0).toLowerCase(Locale.ROOT)));
    bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
    dimensions = mockStatic(Dimensions.class);
    try (var ignored = mockConstruction(CompletePortalLoader.class)) {
      var manager = new CompletePortalManager(plugin);
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    }
    listener = new PortalListener(plugin);
  }

  @AfterEach
  void reset() {
    worlds.clear();
    when(plugin.getConfig()).thenReturn(new YamlConfiguration());
    new DimensionsSettings(plugin);
    DimensionsSettings.setDefaultWorld();
    dimensions.close();
    bukkit.close();
  }

  private World world(String name, int min, int max, double size) {
    var world = mock(World.class);
    var border = mock(WorldBorder.class);
    when(world.getName()).thenReturn(name);
    when(world.getMinHeight()).thenReturn(min);
    when(world.getMaxHeight()).thenReturn(max);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.getSize()).thenReturn(size);
    when(border.isInside(any())).thenReturn(true);
    worlds.put(name.toLowerCase(Locale.ROOT), world);
    return world;
  }

  private void start() {
    new DimensionsSettings(plugin);
    DimensionsSettings.setDefaultWorld();
    clearInvocations(plugin);
  }

  private void announce(World world) {
    listener.onWorldLoad(new WorldLoadEvent(world));
  }

  @Test
  void aLateDestinationUsesTheConfiguredScaleAndHeightForTheFirstTrip() {
    World home = world("home", 0, 256, 4000);
    config.set("Worlds.moon.Size", 1000);
    config.set("Worlds.moon.MinHeight", 20);
    config.set("Worlds.moon.MaxHeight", 148);
    start();
    World moon = world("Moon", -64, 320, 16000);
    announce(moon);
    var frame =
        PortalGeometry.nullGeometry()
            .createGeometry(new Vector(38, 125, -81), new Vector(41, 130, -81));
    var portal = new CompletePortal(mock(CustomPortal.class), home, frame);
    Location target = portal.getDestinationLocation(null, moon);
    assertEquals(new Location(moon, 10, 84, -20.125), target);
    assertSame(home, DimensionsSettings.fallbackWorld);
    verify(plugin, never()).saveConfig();
  }

  @Test
  void theConfiguredFallbackTakesOverWhenItAppearsAndFollowsAReplacement() {
    World home = world("home", 0, 256, 4000);
    config.set("fallbackWorld", "Lobby");
    start();
    announce(world("other", -64, 320, 1000));
    assertSame(home, DimensionsSettings.fallbackWorld);
    World lobby = world("lobby", -64, 320, 1000);
    announce(lobby);
    assertSame(lobby, DimensionsSettings.fallbackWorld);
    World replacement = world("lobby", 0, 128, 900);
    announce(replacement);
    announce(lobby);
    assertSame(replacement, DimensionsSettings.fallbackWorld);
    verify(plugin, never()).saveConfig();
  }

  @Test
  void aReplacementRevalidatesConfiguredBoundsAgainstTheNewWorld() {
    var original = world("mines", -64, 320, 4000);
    config.set("Worlds.mines.MinHeight", -60);
    config.set("Worlds.mines.MaxHeight", -10);
    start();
    var replacement = world("mines", 0, 128, 500);
    announce(replacement);
    announce(original);
    var loaded = DimensionsSettings.getWorldConfiguration(replacement);
    assertEquals(0, loaded.getMinHeight());
    assertEquals(128, loaded.getMaxHeight());
    assertEquals(500, loaded.getSize());
    assertSame(replacement, DimensionsSettings.fallbackWorld);
  }

  @Test
  void unavailableConfiguredFallbackUsesTheFirstRemainingWorldUntilItReturns() {
    var home = world("home", -64, 320, 4000);
    var lobby = world("lobby", 0, 128, 500);
    config.set("fallbackWorld", "lobby");
    start();
    assertSame(lobby, DimensionsSettings.fallbackWorld);
    try (var scheduler = mockStatic(DimensionsScheduler.class)) {
      scheduler
          .when(() -> DimensionsScheduler.run(eq(plugin), any(Runnable.class)))
          .thenAnswer(
              call -> {
                worlds.remove("lobby");
                call.<Runnable>getArgument(1).run();
                return null;
              });
      listener.onWorldUnload(new WorldUnloadEvent(lobby));
    }
    assertSame(home, DimensionsSettings.fallbackWorld);
    var replacement = world("lobby", 0, 128, 900);
    announce(replacement);
    assertSame(replacement, DimensionsSettings.fallbackWorld);
    verify(plugin, never()).saveConfig();
  }

  @Test
  void removingWorldOverridesOnReloadAlsoClearsWaitingSettings() {
    World home = world("home", 0, 256, 4000);
    config.set("Worlds.moon.Size", 1000);
    config.set("fallbackWorld", "moon");
    start();
    when(plugin.getConfig()).thenReturn(new YamlConfiguration());
    start();
    World moon = world("moon", -64, 320, 16000);
    announce(moon);
    assertEquals(16000, DimensionsSettings.getWorldConfiguration(moon).getSize());
    assertSame(home, DimensionsSettings.fallbackWorld);
  }

  @Test
  void quotedNumbersScaleBothStartupAndLateWorlds() throws Exception {
    World home = world("home", -64, 320, 4000);
    config.loadFromString(
        """
        Worlds:
          home:
            MinHeight: "-20"
            MaxHeight: " 300 "
            Size: "2500.5"
          late:
            MinHeight: "100"
            MaxHeight: "180"
            Size: "1.25e3"
        """);
    start();
    World late = world("late", 0, 256, 8000);
    announce(late);
    var from = DimensionsSettings.getWorldConfiguration(home);
    assertEquals(-20, from.getMinHeight());
    assertEquals(300, from.getMaxHeight());
    assertEquals(2500.5, from.getSize());
    var to = DimensionsSettings.getWorldConfiguration(late);
    assertEquals(100, to.getMinHeight());
    assertEquals(180, to.getMaxHeight());
    assertEquals(1250, to.getSize());
  }

  @Test
  void outOfRangeOrFractionalHeightsCannotBecomeDifferentValidBounds() {
    World home = world("home", -64, 320, 4000);
    config.set("Worlds.home.MinHeight", 4_294_967_296L + 20);
    config.set("Worlds.home.MaxHeight", 120);
    config.set("Worlds.home.Size", 75.25);
    config.set("Worlds.late.MinHeight", 64);
    config.set("Worlds.late.MaxHeight", 124.75);
    config.set("Worlds.late.Size", "Infinity");
    start();
    World late = world("late", 0, 256, 8000);
    announce(late);
    var from = DimensionsSettings.getWorldConfiguration(home);
    assertEquals(-64, from.getMinHeight());
    assertEquals(320, from.getMaxHeight());
    assertEquals(75.25, from.getSize());
    var to = DimensionsSettings.getWorldConfiguration(late);
    assertEquals(0, to.getMinHeight());
    assertEquals(256, to.getMaxHeight());
    assertEquals(8000, to.getSize());
    verify(plugin.getLogger()).warning(contains("Invalid height range for home"));
    verify(plugin.getLogger()).warning(contains("Invalid height range for late"));
    verify(plugin.getLogger()).warning(contains("Invalid world size for late"));
  }
}
