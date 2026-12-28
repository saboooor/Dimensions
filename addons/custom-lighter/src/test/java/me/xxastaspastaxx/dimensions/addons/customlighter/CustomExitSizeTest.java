package me.xxastaspastaxx.dimensions.addons.customlighter;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashSet;
import me.xxastaspastaxx.dimensions.addons.customlighter.framemanager.FrameManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class CustomExitSizeTest {
  @Test
  void onlyTheApprovedExitRectangleIsTouched() {
    var world = mock(World.class);
    var frame = mock(FrameManager.class);
    var type = mock(CustomPortal.class);
    when(type.getFixedExitPortalWidth()).thenReturn(3);
    when(type.getFixedExitPortalHeight()).thenReturn(4);
    var geometry = new CustomPortalGeometry(new Vector(0, 60, 0), new Vector(9, 67, 0), frame);
    var block = mock(Block.class);
    var solid = mock(Material.class);
    when(solid.isSolid()).thenReturn(true);
    when(block.getRelative(BlockFace.DOWN)).thenReturn(block);
    when(block.getType()).thenReturn(solid);
    var visited = new HashSet<Vector>();
    when(world.getBlockAt(any(Location.class)))
        .thenAnswer(
            call -> {
              Location point = call.getArgument(0);
              visited.add(point.toBlockLocation().toVector());
              return block;
            });

    geometry.buildPortal(new Location(world, -2.75, 60.2, 0.8), world, type);
    assertEquals(20, visited.size());
    assertTrue(visited.contains(new Vector(-3, 60, 0)));
    assertTrue(visited.contains(new Vector(0, 64, 0)));
    verify(frame, times(14)).placeBlock(block);
    verify(block, times(6)).setType(Material.AIR);
    visited.clear();
    geometry.buildEntrance(new Location(world, -2.75, 60.2, 0.8), world, type);
    assertEquals(80, visited.size());
    assertTrue(visited.contains(new Vector(6, 67, 0)));
  }
}
