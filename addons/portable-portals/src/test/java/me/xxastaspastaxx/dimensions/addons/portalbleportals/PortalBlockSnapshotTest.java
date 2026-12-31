package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.Gson;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.xxastaspastaxx.dimensions.AxisOrFace;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PortalBlockSnapshotTest {
  private final World world = mock(World.class);
  private final CustomPortal portal = mock(CustomPortal.class);
  private final Material material = mock(Material.class);
  private final Map<Vector, Block> blocks = new HashMap<>();
  private final Map<Vector, BlockData> contents = new HashMap<>();
  private final BlockData stone = data("minecraft:stone");
  private final BlockData frame = data("minecraft:obsidian");
  private final BlockData air = data("minecraft:air");

  private static BlockData data(String name) {
    var data = mock(BlockData.class);
    when(data.getAsString()).thenReturn(name);
    return data;
  }

  @BeforeEach
  void setup() {
    when(world.getName()).thenReturn("build");
    when(world.getMinHeight()).thenReturn(-64);
    when(world.getMaxHeight()).thenReturn(320);
    when(world.getBlockAt(anyInt(), anyInt(), anyInt()))
        .thenAnswer(
            i ->
                block(
                    new Vector(
                        (int) i.getArgument(0), (int) i.getArgument(1), (int) i.getArgument(2))));
    when(world.getBlockAt(any(Location.class)))
        .thenAnswer(i -> block(((Location) i.getArgument(0)).toVector()));
    when(portal.getFixedExitPortalWidth()).thenReturn(-1);
    when(portal.getFixedExitPortalHeight()).thenReturn(-1);
    var axis = mock(AxisOrFace.class);
    when(portal.getAxisOrFace()).thenReturn(axis);
    when(portal.getOutsideMaterial()).thenReturn(material);
    when(material.createBlockData()).thenReturn(frame);
    when(axis.getNewData(frame)).thenReturn(frame);
  }

  private Block block(Vector pos) {
    return blocks.computeIfAbsent(
        pos,
        v -> {
          Block block = mock(Block.class);
          when(block.getType()).thenReturn(material);
          when(block.getX()).thenReturn(v.getBlockX());
          when(block.getY()).thenReturn(v.getBlockY());
          when(block.getZ()).thenReturn(v.getBlockZ());
          when(block.getLocation()).thenReturn(v.toLocation(world));
          when(block.getRelative(any(BlockFace.class)))
              .thenAnswer(i -> block(v.clone().add(((BlockFace) i.getArgument(0)).getDirection())));
          when(block.getBlockData()).thenAnswer(i -> contents.getOrDefault(v, stone));
          doAnswer(i -> contents.put(v, i.getArgument(0))).when(block).setBlockData(any());
          doAnswer(i -> contents.put(v, i.getArgument(0)))
              .when(block)
              .setBlockData(any(), eq(false));
          doAnswer(i -> contents.put(v, air)).when(block).setType(Material.AIR);
          return block;
        });
  }

  @Test
  void wideFramesInteriorsAndBothPlatformsSurviveJsonWithoutOverwritingLaterEdits() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(() -> Bukkit.createBlockData("minecraft:stone")).thenReturn(stone);
      for (var end : List.of(new Vector(7, 4, 0), new Vector(0, 4, 7))) {
        contents.clear();
        var geometry = PortalGeometry.nullGeometry().createGeometry(new Vector(), end);
        var snapshot = PortalBlockSnapshot.capture(world, geometry);
        geometry.buildPortal(new Location(world, 0, 0, 0), world, portal);
        var changes = snapshot.changes();
        assertEquals(8 * 5 + 2 * 6, changes.size());
        var later = data("minecraft:gold_block");
        contents.put(end, later);
        var json = new Gson();
        PortalBlockSnapshot.restore(
            world,
            json.fromJson(json.toJson(changes), List.class),
            mock(CompletePortalManager.class));
        contents.forEach((v, d) -> assertSame(v.equals(end) ? later : stone, d));
      }
    }
  }

  @Test
  void horizontalFootprintIncludesThePlatformAndSavesOnlyChanges() {
    var geometry = PortalGeometry.nullGeometry().createGeometry(new Vector(), new Vector(3, 0, 5));
    geometry.getInsideMin().setY(0);
    var snapshot = PortalBlockSnapshot.capture(world, geometry);
    assertEquals(24 + 8, blocks.size());
    contents.put(new Vector(2, -1, 2), frame);
    contents.put(new Vector(3, 0, 5), frame);
    assertEquals(2, snapshot.changes().size());
  }

  @Test
  void refusesOutOfWorldAndTileDataBeforeAnyChanges() {
    var geometry =
        PortalGeometry.nullGeometry().createGeometry(new Vector(0, 318, 0), new Vector(3, 322, 0));
    assertNull(PortalBlockSnapshot.capture(world, geometry));
    assertTrue(blocks.isEmpty());
    geometry = PortalGeometry.nullGeometry().createGeometry(new Vector(), new Vector(3, 4, 0));
    var tile = mock(TileState.class);
    when(block(new Vector(2, 3, 0)).getState(false)).thenReturn(tile);
    assertNull(PortalBlockSnapshot.capture(world, geometry));
    assertTrue(contents.isEmpty());
  }

  @Test
  void oversizedCornerDistancesCannotWrapIntoASmallerSnapshot() {
    var factory = PortalGeometry.nullGeometry();
    for (var end : List.of(new Vector(259, 4, 0), new Vector(0, 260, 3))) {
      assertNull(PortalBlockSnapshot.capture(world, factory.createGeometry(new Vector(), end)));
    }
    assertTrue(blocks.isEmpty());
  }

  @Test
  void placementRefusesToReplaceAnotherPortalsFrameInteriorOrPlatform() {
    var player = mock(Player.class);
    var factory = PortalGeometry.nullGeometry();
    var occupied = mock(CompletePortal.class);
    try (var dimensions = mockStatic(Dimensions.class);
        var geometry = mockStatic(PortalGeometry.class)) {
      geometry.when(() -> PortalGeometry.getPortalGeometry(portal)).thenReturn(factory);
      for (var point : List.of(new Vector(0, 1, 0), new Vector(1, 1, 0), new Vector(1, 0, -1))) {
        var manager = mock(CompletePortalManager.class);
        dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
        when(manager.getCompletePortal(point.toLocation(world), true, true)).thenReturn(occupied);
        when(manager.createNew(any(), any(), any(), any())).thenAnswer(i -> i.getArgument(0));
        new DimensionsPortablePortals()
            .buildPortal(
                portal,
                player,
                new Location(world, 2, 0, 0),
                false,
                2,
                4,
                true,
                0,
                List.of(),
                0,
                null,
                null);
        assertTrue(contents.isEmpty());
        verify(manager, never()).createNew(any(), any(), any(), any());
      }
    }
  }

  private Map<String, Object> change(Number x, Number y, Number z) {
    return Map.of(
        "x", x, "y", y, "z", z, "before", "minecraft:stone", "placed", "minecraft:obsidian");
  }

  @Test
  void rollbackLeavesStoredDataAndNewPortalsOnTheEdgeAlone() {
    var manager = mock(CompletePortalManager.class);
    var shared = new Vector(0, 0, 0);
    var container = new Vector(1, 0, 0);
    var unchanged = new Vector(2, 0, 0);
    for (var position : List.of(shared, container, unchanged)) contents.put(position, frame);
    when(manager.getCompletePortal(shared.toLocation(world), true, true))
        .thenReturn(mock(CompletePortal.class));
    when(block(container).getState(false)).thenReturn(mock(TileState.class));
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(() -> Bukkit.createBlockData("minecraft:stone")).thenReturn(stone);
      PortalBlockSnapshot.restore(
          world, List.of(change(0, 0, 0), change(1, 0, 0), change(2, 0, 0)), manager);
    }
    assertSame(frame, contents.get(shared));
    assertSame(frame, contents.get(container));
    assertSame(stone, contents.get(unchanged));
  }

  @Test
  void invalidSavedCoordinatesCannotWrapOrRoundToAnUnrelatedBlock() {
    PortalBlockSnapshot.restore(
        world,
        List.of(
            change(4294967296L, 0, 0),
            change(0, 0.5, 0),
            change(0, 0, Double.NaN),
            change(0, 320, 0)),
        mock(CompletePortalManager.class));
    assertTrue(blocks.isEmpty());
  }

  @Test
  void fixedExitsCannotResizeTheRequestedEntranceOrItsRollback() {
    when(portal.getFixedExitPortalWidth()).thenReturn(7);
    when(portal.getFixedExitPortalHeight()).thenReturn(6);
    assertRejectedBuild(false, false);
    assertEquals(24, blocks.size());
    assertFalse(blocks.containsKey(new Vector(4, 0, 0)));
  }

  @Test
  void aSmallerFixedExitDoesNotLeaveAGapInTheEntrance() {
    when(portal.getFixedExitPortalWidth()).thenReturn(2);
    when(portal.getFixedExitPortalHeight()).thenReturn(2);
    assertRejectedBuild(false, false);
  }

  @Test
  void rejectedIgnitionRollsBackEvenAPublicBuild() {
    assertRejectedBuild(false, false);
  }

  @Test
  void registrationExceptionsRestoreTheFrameAndPropagateTheOriginalFailure() {
    assertRejectedBuild(true, false);
  }

  @Test
  void registrationExceptionsPreserveAReplacementPortal() {
    assertRejectedBuild(true, true);
  }

  private void assertRejectedBuild(boolean throwsError, boolean replacement) {
    var manager = mock(CompletePortalManager.class);
    var player = mock(Player.class);
    var factory = PortalGeometry.nullGeometry();
    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class);
        var geometry = mockStatic(PortalGeometry.class)) {
      bukkit.when(() -> Bukkit.createBlockData("minecraft:stone")).thenReturn(stone);
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      geometry.when(() -> PortalGeometry.getPortalGeometry(portal)).thenReturn(factory);
      var failure = new IllegalStateException("registration failed");
      if (throwsError)
        when(manager.createNew(any(), eq(player), eq(CustomPortalIgniteCause.PLUGIN), isNull()))
            .thenThrow(failure);
      if (replacement)
        when(manager.getCompletePortal(any(Location.class), eq(false), eq(false)))
            .thenReturn(mock(CompletePortal.class));
      Runnable build =
          () ->
              new DimensionsPortablePortals()
                  .buildPortal(
                      portal,
                      player,
                      new Location(world, 2, 0, 0),
                      false,
                      2,
                      4,
                      true,
                      0,
                      List.of(),
                      0,
                      null,
                      null);
      if (throwsError) assertSame(failure, assertThrows(IllegalStateException.class, build::run));
      else build.run();
      verify(manager).createNew(any(), eq(player), eq(CustomPortalIgniteCause.PLUGIN), isNull());
      assertEquals(24, contents.size());
      if (replacement) assertTrue(contents.containsValue(frame));
      else contents.values().forEach(d -> assertSame(stone, d));
    }
  }

  @Test
  void restoresOnlyAfterAnAcceptedBreakWithoutAReplacementPortal() {
    var manager = mock(CompletePortalManager.class);
    var player = mock(Player.class);
    var factory = PortalGeometry.nullGeometry();
    var addon = new DimensionsPortablePortals();
    when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    when(manager.createNew(any(), eq(player), eq(CustomPortalIgniteCause.PLUGIN), isNull()))
        .thenAnswer(i -> i.getArgument(0));
    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class);
        var geometry = mockStatic(PortalGeometry.class);
        var scheduler = mockStatic(DimensionsScheduler.class)) {
      bukkit.when(() -> Bukkit.createBlockData("minecraft:stone")).thenReturn(stone);
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      geometry.when(() -> PortalGeometry.getPortalGeometry(portal)).thenReturn(factory);
      addon.buildPortal(
          portal,
          player,
          new Location(world, 2, 0, 0),
          false,
          2,
          4,
          false,
          0,
          List.of(),
          0,
          null,
          null);
      var built = ArgumentCaptor.forClass(CompletePortal.class);
      verify(manager)
          .createNew(built.capture(), eq(player), eq(CustomPortalIgniteCause.PLUGIN), isNull());
      var complete = built.getValue();
      var event = new CustomPortalBreakEvent(complete, CustomPortalDestroyCause.PLUGIN, null);
      addon.postPortalDestroy(event);
      var action = ArgumentCaptor.forClass(Runnable.class);
      scheduler.verify(
          () ->
              DimensionsScheduler.runDelayed(
                  isNull(), eq(complete.getCenter()), action.capture(), eq(2L)));
      assertTrue(contents.containsValue(frame));
      event.setCancelled(true);
      action.getValue().run();
      assertTrue(contents.containsValue(frame));
      event.setCancelled(false);
      var replacement = mock(World.class);
      bukkit.when(() -> Bukkit.getWorld("build")).thenReturn(replacement);
      action.getValue().run();
      assertTrue(contents.containsValue(frame));
      bukkit.when(() -> Bukkit.getWorld("build")).thenReturn(world);
      dimensions
          .when(Dimensions::getCompletePortalManager)
          .thenReturn(mock(CompletePortalManager.class));
      action.getValue().run();
      assertTrue(contents.containsValue(frame));
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      when(manager.getCompletePortal(complete.getCenter(), false, false))
          .thenReturn(complete)
          .thenReturn(null);
      action.getValue().run();
      assertTrue(contents.containsValue(frame));
      action.getValue().run();
      contents.values().forEach(d -> assertSame(stone, d));
    }
  }
}
