package me.xxastaspastaxx.dimensions;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Set;
import org.bukkit.Axis;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Orientable;
import org.junit.jupiter.api.Test;

class AxisOrFaceTest {
  @Test
  void unrelatedBlocksCannotMatchOrThrowDuringPlacement() {
    BlockData stone = mock(BlockData.class);
    for (String setting : new String[] {"x", "North"}) {
      AxisOrFace restriction = new AxisOrFace(setting);
      assertFalse(restriction.supports(stone));
      assertFalse(restriction.isData(stone));
      assertSame(stone, restriction.getNewData(stone));
    }
    var any = new AxisOrFace("all");
    assertTrue(any.supports(stone));
    assertTrue(any.isData(stone));
    assertSame(stone, any.getNewData(stone));
    verifyNoInteractions(stone);
  }

  @Test
  void unsupportedDirectionsDoNotCountAsMatchingFaces() {
    var facing = mock(Directional.class);
    when(facing.getFaces()).thenReturn(Set.of(BlockFace.NORTH, BlockFace.SOUTH));
    when(facing.getFacing()).thenReturn(BlockFace.NORTH);
    var up = new AxisOrFace("up");
    assertFalse(up.isData(facing));
    up.getNewData(facing);
    verify(facing, never()).setFacing(any());
    var south = new AxisOrFace("south");
    assertTrue(south.supports(facing));
    assertFalse(south.isData(facing));
    south.getNewData(facing);
    verify(facing).setFacing(BlockFace.SOUTH);
    when(facing.getFacing()).thenReturn(BlockFace.SOUTH);
    assertTrue(south.isData(facing));
  }

  @Test
  void onlyAvailableAxesCanBePlaced() {
    var block = mock(Orientable.class);
    when(block.getAxes()).thenReturn(Set.of(Axis.X, Axis.Z));
    when(block.getAxis()).thenReturn(Axis.X);
    var vertical = new AxisOrFace("y");
    assertFalse(vertical.supports(block));
    assertFalse(vertical.isData(block));
    vertical.getNewData(block);
    verify(block, never()).setAxis(any());
    var along = new AxisOrFace("X");
    assertTrue(along.supports(block));
    assertTrue(along.isData(block));
    along.getNewData(block);
    verify(block).setAxis(Axis.X);
  }
}
