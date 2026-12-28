package me.xxastaspastaxx.dimensions.customportal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Set;
import org.bukkit.Axis;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Orientable;
import org.junit.jupiter.api.Test;

class PortalInteriorTest {
  @Test
  void customStatesWithoutTheRequestedAxisOrFaceKeepTheirOriginalOrientation() {
    var oriented = mock(Orientable.class);
    when(oriented.getAxes()).thenReturn(Set.of(Axis.Y));
    assertSame(oriented, CustomPortalLoader.getInsideBlockData(true, oriented));
    verify(oriented, never()).setAxis(any());
    var facing = mock(Directional.class);
    when(facing.getFaces()).thenReturn(Set.of(BlockFace.UP, BlockFace.DOWN));
    assertSame(facing, CustomPortalLoader.getInsideBlockData(true, facing));
    verify(facing, never()).setFacing(any());
  }

  @Test
  void eachMultipleFacingConnectionIsCheckedBeforePlacement() {
    var data = mock(MultipleFacing.class);
    when(data.getAllowedFaces()).thenReturn(Set.of(BlockFace.EAST, BlockFace.SOUTH));
    CustomPortalLoader.getInsideBlockData(false, data);
    verify(data).setFace(BlockFace.EAST, true);
    verify(data, never()).setFace(BlockFace.WEST, true);
    CustomPortalLoader.getInsideBlockData(true, data);
    verify(data).setFace(BlockFace.SOUTH, true);
    verify(data, never()).setFace(BlockFace.NORTH, true);
  }

  @Test
  void supportedBlocksStillUseTheConfiguredPrimaryStateAndAlternateAxis() {
    var oriented = mock(Orientable.class);
    when(oriented.getAxes()).thenReturn(Set.of(Axis.X, Axis.Z));
    var facing = mock(Directional.class);
    when(facing.getFaces()).thenReturn(Set.of(BlockFace.EAST, BlockFace.NORTH));
    CustomPortalLoader.getInsideBlockData(false, oriented);
    CustomPortalLoader.getInsideBlockData(false, facing);
    verify(oriented, never()).setAxis(any());
    verify(facing, never()).setFacing(any());
    CustomPortalLoader.getInsideBlockData(true, oriented);
    CustomPortalLoader.getInsideBlockData(true, facing);
    verify(oriented).setAxis(Axis.Z);
    verify(facing).setFacing(BlockFace.NORTH);
  }
}
