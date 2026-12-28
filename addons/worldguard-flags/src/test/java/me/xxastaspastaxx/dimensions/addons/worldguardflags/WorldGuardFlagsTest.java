package me.xxastaspastaxx.dimensions.addons.worldguardflags;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.StringFlag;
import com.sk89q.worldguard.protection.flags.registry.SimpleFlagRegistry;
import me.xxastaspastaxx.dimensions.Dimensions;
import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class WorldGuardFlagsTest {
  private final SimpleFlagRegistry registry = new SimpleFlagRegistry();

  @AfterEach
  void reset() {
    WorldGuardFlags.worldGuard = null;
    WorldGuardFlags.enabled = false;
    WorldGuardFlags.IgniteCustomPortal = null;
    WorldGuardFlags.UseCustomPortal = null;
    WorldGuardFlags.DestroyCustomPortal = null;
  }

  private void load() {
    try (var worldGuard = mockStatic(WorldGuard.class)) {
      var instance = mock(WorldGuard.class);
      worldGuard.when(WorldGuard::getInstance).thenReturn(instance);
      when(instance.getFlagRegistry()).thenReturn(registry);
      new WorldGuardFlags();
    }
  }

  @Test
  void reusesFirstFlagAndStillRegistersUseAndDestroy() {
    var ignite = new StateFlag("ignite-custom-portal", false);
    registry.register(ignite);
    load();
    assertSame(ignite, WorldGuardFlags.IgniteCustomPortal);
    assertNotNull(WorldGuardFlags.UseCustomPortal);
    assertSame(registry.get("use-custom-portal"), WorldGuardFlags.UseCustomPortal);
    assertNotNull(WorldGuardFlags.DestroyCustomPortal);
    assertSame(registry.get("destroy-custom-portal"), WorldGuardFlags.DestroyCustomPortal);
  }

  @Test
  void ignoresIncompatibleFlagWithoutLeavingOthersUnregisteredOrStale() {
    var use = new StringFlag("use-custom-portal");
    registry.register(use);
    WorldGuardFlags.UseCustomPortal = new StateFlag("use-custom-portal", true);
    load();
    assertSame(use, registry.get("use-custom-portal"));
    assertNull(WorldGuardFlags.UseCustomPortal);
    assertNotNull(WorldGuardFlags.IgniteCustomPortal);
    assertNotNull(WorldGuardFlags.DestroyCustomPortal);
  }

  @Test
  void reusesFlagsAfterTheRegistryCloses() {
    load();
    var ignite = WorldGuardFlags.IgniteCustomPortal;
    var use = WorldGuardFlags.UseCustomPortal;
    var destroy = WorldGuardFlags.DestroyCustomPortal;
    registry.setInitialized(true);
    load();
    assertSame(ignite, WorldGuardFlags.IgniteCustomPortal);
    assertSame(use, WorldGuardFlags.UseCustomPortal);
    assertSame(destroy, WorldGuardFlags.DestroyCustomPortal);
  }

  @Test
  void hasAPlatformAsSoonAsEventsAreRegisteredAndRestoresItOnReload() {
    var addon = new DimensionsWorldGuardFlags();
    var plugin = mock(Dimensions.class);
    var plugins = mock(PluginManager.class);
    var platform = mock(WorldGuardPlatform.class);
    try (var worldGuard = mockStatic(WorldGuard.class);
        var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
      when(plugins.getPlugin("WorldGuard")).thenReturn(plugin);
      var instance = mock(WorldGuard.class);
      worldGuard.when(WorldGuard::getInstance).thenReturn(instance);
      when(instance.getFlagRegistry()).thenReturn(registry);
      when(instance.getPlatform()).thenReturn(platform);
      doAnswer(
              call -> {
                assertTrue(WorldGuardFlags.enabled);
                assertSame(platform, WorldGuardFlags.worldGuard);
                return null;
              })
          .when(plugins)
          .registerEvents(addon, plugin);
      assertTrue(addon.onLoad(plugin));
      addon.onEnable(plugin);
      addon.onDisable();
      assertFalse(WorldGuardFlags.enabled);
      assertNull(WorldGuardFlags.worldGuard);
      addon.onEnable(plugin);
      verify(plugins, times(2)).registerEvents(addon, plugin);
    }
  }
}
