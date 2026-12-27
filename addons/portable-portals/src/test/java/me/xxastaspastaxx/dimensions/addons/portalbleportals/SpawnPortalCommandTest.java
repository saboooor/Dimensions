package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class SpawnPortalCommandTest {
  private final DimensionsPortablePortals addon = mock(DimensionsPortablePortals.class);
  private final SpawnPortalCommand command =
      new SpawnPortalCommand("spawnPortal", "", new String[] {"build"}, "", "", true, addon);
  private final Player player = mock(Player.class);
  private final CustomPortal portal = mock(CustomPortal.class);
  private final DimensionsAddonManager addons = mock(DimensionsAddonManager.class);
  private final World world = mock(World.class);
  private final Location block = new Location(world, 10, 65, 12);
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsUtils> utils;

  @BeforeEach
  void setup() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    utils = mockStatic(DimensionsUtils.class);
    var manager = mock(CustomPortalManager.class);
    dimensions.when(Dimensions::getCustomPortalManager).thenReturn(manager);
    dimensions.when(Dimensions::getAddonManager).thenReturn(addons);
    when(manager.getCustomPortal("test")).thenReturn(portal);
    when(portal.isEnabled()).thenReturn(true);
    when(portal.getMinimumWidth()).thenReturn(4);
    when(portal.getMaximumWidth()).thenReturn(14);
    when(portal.getMinimumHeight()).thenReturn(5);
    when(portal.getMaximumHeight()).thenReturn(15);
    when(player.getWorld()).thenReturn(world);
    when(player.getLocation()).thenReturn(block);
    var hit = mock(Block.class);
    when(hit.getLocation()).thenReturn(block);
    when(player.getLineOfSight(null, 5)).thenReturn(List.of(hit));
  }

  @AfterEach
  void cleanup() {
    utils.close();
    dimensions.close();
    bukkit.close();
  }

  @Test
  void malformedOptionsStopBeforeTargetingOrBuilding() {
    String[] invalid = {
      "-width",
      "-width 1",
      "-height 16",
      "-width 4 -width 6",
      "-height abc",
      "-time 2147484",
      "-uses -2",
      "-public no",
      "-timeEffects 50->x",
      "-time 1 -timeEffects 0->x",
      "-time 1 -timeEffects 1500->x",
      "-time 1 -timeEffects 200",
      "-location 1,2",
      "-location 1,2,3,4",
      "-location 1,NaN,2",
      "-location -1,Infinity,3",
      "-world missing",
      "-unknown 3",
      "-player -time 30"
    };
    for (String options : invalid) {
      command.execute(player, ("spawnPortal -portal test " + options).split(" "));
    }
    verify(player, times(invalid.length)).sendMessage(anyString());
    verify(player, never()).getLineOfSight(null, 5);
    verifyNoInteractions(addon);
  }

  @Test
  void missingDependenciesAndAnEmptySightLineCannotLeaveAPermanentPortal() {
    command.execute(player, "build -portal test -time 3".split(" "));
    command.execute(player, "build -portal test -uses 1".split(" "));
    when(player.getLineOfSight(null, 5)).thenReturn(List.of());
    command.execute(player, "build -portal test".split(" "));
    verify(player, times(3)).sendMessage(anyString());
    verifyNoInteractions(addon);
  }

  @Test
  void openAirUsesTheLastBlockInRange() {
    var first = mock(Block.class);
    var last = mock(Block.class);
    utils.when(() -> DimensionsUtils.isAir(first)).thenReturn(true);
    utils.when(() -> DimensionsUtils.isAir(last)).thenReturn(true);
    when(last.getLocation()).thenReturn(block);
    when(player.getLineOfSight(null, 5)).thenReturn(List.of(first, last));
    command.execute(player, "build -portal test".split(" "));
    verify(addon)
        .buildSizedPortal(portal, player, block, false, 4, 5, true, 0, List.of(), 0, null, null);
  }

  @Test
  void disabledPortalsCannotModifyTheWorld() {
    when(portal.isEnabled()).thenReturn(false);
    command.execute(player, "build -portal test".split(" "));
    verify(player).sendMessage(contains("disabled"));
    verify(player, never()).getLineOfSight(null, 5);
    verifyNoInteractions(addon);
  }

  @Test
  void usesWorksWithOnlyLimitedUsesAndKeepsNegativeCoordinatesAndOddWidth() {
    when(addons.getAddonByName("DimensionsLimitedUsesAddon")).thenReturn(addon);
    command.execute(
        player,
        "build -portal test -width 5 -uses 2 -location -2.5,64,-10 -public false".split(" "));
    verify(addon)
        .buildSizedPortal(
            portal,
            player,
            block,
            false,
            5,
            5,
            false,
            0,
            List.of(),
            2,
            new Location(world, -2.5, 64, -10),
            null);
    verify(addons, never()).getAddonByName("DimensionsTimedPortalsAddon");
  }

  @Test
  void consoleCanUseATimerWithOrWithoutEffects() {
    CommandSender console = mock(CommandSender.class);
    bukkit.when(() -> Bukkit.getPlayer("Alex")).thenReturn(player);
    when(addons.getAddonByName("DimensionsTimedPortalsAddon")).thenReturn(addon);
    command.execute(console, "spawnPortal -portal test".split(" "));
    verify(console).sendMessage(anyString());
    command.execute(console, "spawnPortal -player Alex -portal test -time 5".split(" "));
    command.execute(
        console,
        "spawnPortal -player Alex -portal test -time 5 -timeEffects 50->x,5000->y".split(" "));
    verify(addon)
        .buildSizedPortal(portal, player, block, false, 4, 5, true, 5000, List.of(), 0, null, null);
    verify(addon)
        .buildSizedPortal(
            portal,
            player,
            block,
            false,
            4,
            5,
            true,
            5000,
            List.of("50->x", "5000->y"),
            0,
            null,
            null);
  }

  @Test
  void calculatesInclusiveBoundsForOddFramesAndHorizontalSquares() {
    var actual = new DimensionsPortablePortals();
    var factory = mock(PortalGeometry.class);
    // Stop at the geometry factory, before any world edits.
    class BoundsCaptured extends RuntimeException {}
    when(factory.createGeometry(any(), any())).thenThrow(new BoundsCaptured());
    try (var geometry = mockStatic(PortalGeometry.class)) {
      geometry.when(() -> PortalGeometry.getPortalGeometry(portal)).thenReturn(factory);
      assertThrows(
          BoundsCaptured.class,
          () ->
              actual.buildSizedPortal(
                  portal, player, block, false, 5, 6, true, 0, List.of(), 0, null, null));
      verify(factory).createGeometry(new Vector(8, 65, 12), new Vector(12, 70, 12));
      assertThrows(
          BoundsCaptured.class,
          () ->
              actual.buildPortal(
                  portal, player, block, true, 2, 4, true, 0, List.of(), 0, null, null));
      verify(factory).createGeometry(new Vector(10, 65, 10), new Vector(10, 69, 13));
      DimensionsAddon.setOption(portal, "horizontalPortal", "true");
      assertThrows(
          BoundsCaptured.class,
          () ->
              actual.buildSizedPortal(
                  portal, player, block, true, 5, 6, true, 0, List.of(), 0, null, null));
      verify(factory).createGeometry(new Vector(8, 65, 10), new Vector(12, 65, 14));
    } finally {
      DimensionsAddon.setOption(portal, "horizontalPortal", null);
    }
    assertEquals(new Location(world, 10, 65, 12), block);
  }
}
