package me.xxastaspastaxx.dimensions.addons.stylishportals;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.addons.stylishportals.style.FrameStyle;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class StyledExitSizeTest {
  @Test
  void checkingAnExistingStyledFrameUsesItsConfiguredPattern() {
    var style = mock(FrameStyle.class);
    var block = mock(Block.class);
    var type = mock(CustomPortal.class);
    var geometry = new CustomPortalGeometry(new Vector(), new Vector(3, 4, 0), style);
    when(style.isPortalBlock(block)).thenReturn(true, false);
    assertTrue(geometry.isFrameBlock(type, block));
    assertFalse(geometry.isFrameBlock(type, block));
    verifyNoInteractions(type);
  }

  @Test
  void aFixedZAxisExitDoesNotReuseTheEntranceSizeOrMutateItsCorners() {
    var world = mock(World.class);
    var style = mock(FrameStyle.class);
    var type = mock(CustomPortal.class);
    when(type.getFixedExitPortalWidth()).thenReturn(3);
    when(type.getFixedExitPortalHeight()).thenReturn(4);
    var min = new Vector(10, 60, 1);
    var max = new Vector(10, 70, 10);
    var geometry = new CustomPortalGeometry(min, max, style);
    var target = new Location(world, -1.5, 64, 8.5);
    geometry.buildPortal(target, world, type);
    verify(style).setPortal(target.toBlockLocation(), world, min, new Vector(10, 64, 4), true);
    geometry.buildEntrance(target, world, type);
    verify(style).setPortal(target.toBlockLocation(), world, min, max, true);
    assertEquals(new Vector(10, 60, 1), min);
    assertEquals(new Vector(10, 70, 10), max);
  }
}
