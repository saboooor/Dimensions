package me.xxastaspastaxx.dimensions.addons.pastedportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.junit.jupiter.api.Test;

class PortalSignScannerTest {
  private final Dimensions plugin = mock(Dimensions.class);
  private final World world = mock(World.class);
  private final Chunk chunk = mock(Chunk.class);

  private Block candidate(int x, int y, int z, Material material) {
    var block = mock(Block.class);
    var state = mock(BlockState.class);
    when(state.getBlock()).thenReturn(block);
    when(block.getState()).thenReturn(state);
    when(block.getX()).thenReturn(x);
    when(block.getY()).thenReturn(y);
    when(block.getZ()).thenReturn(z);
    when(block.getType()).thenReturn(material);
    return block;
  }

  @Test
  void onlySignsInsideLoadedIslandBoundsAreVisitedAtAnyElevation() {
    var low = candidate(-16, -40, 0, Material.OAK_WALL_SIGN);
    var high = candidate(-2, 305, 8, Material.OAK_WALL_SIGN);
    var outside = candidate(-1, 80, 0, Material.OAK_WALL_SIGN);
    var other = candidate(-2, 80, 8, Material.CHEST);
    var tiles = List.of(low, high, outside, other);
    when(world.isChunkLoaded(-1, 0)).thenReturn(true);
    when(world.getChunkAt(-1, 0)).thenReturn(chunk);
    when(chunk.getTileEntities(any(), eq(false)))
        .thenAnswer(
            call ->
                tiles.stream()
                    .filter(call.<Predicate<Block>>getArgument(0))
                    .map(Block::getState)
                    .toList());
    try (var scheduler = mockStatic(DimensionsScheduler.class);
        var signs = mockStatic(PastedPortalSign.class)) {
      var tasks = new ArrayList<Runnable>();
      scheduler
          .when(() -> DimensionsScheduler.run(eq(plugin), any(Location.class), any()))
          .thenAnswer(
              call -> {
                Location anchor = call.getArgument(1);
                assertEquals(-16, anchor.getBlockX());
                assertEquals(0, anchor.getBlockZ());
                tasks.add(call.getArgument(2));
                return null;
              });
      PortalSignScanner.scanArea(plugin, world, -17, 0, -2, 8);
      verifyNoInteractions(chunk);
      assertEquals(1, tasks.size());
      tasks.getFirst().run();
      signs.verify(() -> PastedPortalSign.ignite(low, null));
      signs.verify(() -> PastedPortalSign.ignite(high, null));
      signs.verifyNoMoreInteractions();
      verify(world, never()).getChunkAt(-2, 0);
      verify(chunk, never()).getChunkSnapshot(anyBoolean(), anyBoolean(), anyBoolean());
      verify(chunk, never()).getBlock(anyInt(), anyInt(), anyInt());
    }
  }

  @Test
  void unloadingBeforeTheScheduledScanDoesNotReloadAChunk() {
    try (var scheduler = mockStatic(DimensionsScheduler.class)) {
      scheduler
          .when(() -> DimensionsScheduler.run(eq(plugin), any(Location.class), any()))
          .thenAnswer(
              call -> {
                call.<Runnable>getArgument(2).run();
                return null;
              });
      PortalSignScanner.scanChunk(plugin, world, 0, 1, block -> true);
      verify(world).isChunkLoaded(0, 1);
      verify(world, never()).getChunkAt(anyInt(), anyInt());
    }
  }
}
