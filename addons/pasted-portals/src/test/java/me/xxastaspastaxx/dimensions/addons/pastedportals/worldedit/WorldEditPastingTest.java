package me.xxastaspastaxx.dimensions.addons.pastedportals.worldedit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.eventbus.EventBus;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockType;
import java.util.List;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.pastedportals.PastedPortalSign;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WorldEditPastingTest {
  private final World world = mock(World.class);
  private final Actor actor = mock(Actor.class);
  private final Extent extent = mock(Extent.class);
  private final BlockVector3 point = BlockVector3.at(-1, 66, 17);
  private final Location location = new Location(world, -1, 66, 17);

  private static BlockState state(String id) {
    var state = mock(BlockState.class);
    var type = mock(BlockType.class);
    when(state.getBlockType()).thenReturn(type);
    when(type.getId()).thenReturn(id);
    return state;
  }

  @Test
  void onlyChangedOakWallSignsQueueChecksInTheEditedWorld() throws Exception {
    var stone = state("minecraft:stone");
    var sign = state("minecraft:oak_wall_sign");
    var uuid = UUID.randomUUID();
    when(actor.getUniqueId()).thenReturn(uuid);
    var player = mock(Player.class);
    var pasted = mock(Block.class);
    when(world.isChunkLoaded(-1, 1)).thenReturn(true);
    when(world.getBlockAt(location)).thenReturn(pasted);
    when(extent.setBlock(point, stone)).thenReturn(true);
    when(extent.setBlock(point, sign)).thenReturn(false, true);
    var logger = new WorldEditLogger(actor, extent, false, world, () -> true);
    try (var bukkit = mockStatic(Bukkit.class);
        var scheduler = mockStatic(DimensionsScheduler.class);
        var ignition = mockStatic(PastedPortalSign.class);
        var dimensions = mockStatic(Dimensions.class)) {
      bukkit.when(() -> Bukkit.getPlayer(uuid)).thenReturn(player);
      for (int i = 0; i < 1000; i++) assertTrue(logger.setBlock(point, stone));
      assertFalse(logger.setBlock(point, sign));
      scheduler.verifyNoInteractions();
      assertTrue(logger.setBlock(point, sign));
      var callback = ArgumentCaptor.forClass(Runnable.class);
      scheduler.verify(
          () -> DimensionsScheduler.runDelayed(any(), eq(location), callback.capture(), eq(20L)));
      callback.getValue().run();
      ignition.verify(() -> PastedPortalSign.ignite(pasted, player));
      verify(player, never()).getWorld();
    }
  }

  @Test
  void registeringOncePerSessionAndDisablingInvalidatesPendingWork() throws Exception {
    var bus = mock(EventBus.class);
    var bridge = new WorldEditPasting(bus);
    var event = mock(EditSessionEvent.class);
    var target = mock(com.sk89q.worldedit.world.World.class);
    when(target.getName()).thenReturn("edited");
    when(actor.isPlayer()).thenReturn(true);
    when(event.getActor()).thenReturn(actor);
    when(event.getWorld()).thenReturn(target);
    when(event.getExtent()).thenReturn(extent);
    var sign = state("minecraft:oak_wall_sign");
    when(extent.setBlock(point, sign)).thenReturn(true);
    try (var bukkit = mockStatic(Bukkit.class);
        var scheduler = mockStatic(DimensionsScheduler.class);
        var dimensions = mockStatic(Dimensions.class)) {
      bukkit.when(() -> Bukkit.getWorld("edited")).thenReturn(world);
      for (var stage : EditSession.Stage.values()) {
        when(event.getStage()).thenReturn(stage);
        bridge.onEditSessionEventLate(event);
      }
      var logger = ArgumentCaptor.forClass(Extent.class);
      verify(event).setExtent(logger.capture());
      assertTrue(logger.getValue().setBlock(point, sign));
      var callback = ArgumentCaptor.forClass(Runnable.class);
      scheduler.verify(
          () -> DimensionsScheduler.runDelayed(any(), eq(location), callback.capture(), eq(20L)));
      bridge.close();
      bridge.close();
      verify(bus).register(bridge);
      verify(bus).unregister(bridge);
      callback.getValue().run();
      verify(world, never()).isChunkLoaded(anyInt(), anyInt());
      assertTrue(logger.getValue().setBlock(point, sign));
      scheduler.verifyNoMoreInteractions();
    }
  }

  @Test
  void multipleTouchesOfTheSameRemoteFrameScheduleOneRemoval() throws Exception {
    var manager = mock(CompletePortalManager.class);
    var portal = mock(CompletePortal.class);
    var center = new Location(world, 2, 67, 17);
    when(portal.getCenter()).thenReturn(center);
    when(manager.getCompletePortals(location, true, false)).thenReturn(List.of(portal));
    var stone = state("minecraft:stone");
    when(extent.setBlock(point, stone)).thenReturn(true);
    var logger = new WorldEditLogger(actor, extent, true, world, () -> true);
    try (var bukkit = mockStatic(Bukkit.class);
        var scheduler = mockStatic(DimensionsScheduler.class);
        var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      assertTrue(logger.setBlock(point, stone));
      assertTrue(logger.setBlock(point, stone));
      var callback = ArgumentCaptor.forClass(Runnable.class);
      scheduler.verify(() -> DimensionsScheduler.run(any(), eq(center), callback.capture()));
      verify(manager, never()).removePortal(any(), any(), any());
      callback.getValue().run();
      verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);
      verify(world, never()).getBlockAt(any(Location.class));
    }
  }
}
