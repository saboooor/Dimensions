package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashSet;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class PortalFrameTest {
  private final World world = mock(World.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final Block frame = mock(Block.class);
  private final Block air = mock(Block.class);
  private final Block stone = mock(Block.class);
  private final HashSet<Vector> visited = new HashSet<>();
  private Vector obstruction;

  private Location frame(boolean flat, boolean alongZ) {
    when(world.getMinHeight()).thenReturn(-5);
    when(world.getMaxHeight()).thenReturn(0);
    when(type.getMinimumWidth()).thenReturn(3);
    when(type.getMinimumHeight()).thenReturn(3);
    when(type.getMaximumWidth()).thenReturn(128);
    when(type.getMaximumHeight()).thenReturn(128);
    when(frame.getType()).thenReturn(Material.OBSIDIAN);
    when(air.getType()).thenReturn(Material.AIR);
    when(stone.getType()).thenReturn(Material.STONE);
    when(type.isPortalBlock(frame)).thenReturn(true);
    when(world.getBlockAt(anyInt(), anyInt(), anyInt()))
        .thenAnswer(
            call -> {
              int x = call.getArgument(0), y = call.getArgument(1), z = call.getArgument(2);
              var point = new Vector(x, y, z);
              assertTrue(y >= -5 && y < 0, "outside build height");
              assertTrue(visited.add(point), "duplicate read at " + point);
              if (point.equals(obstruction)) return stone;
              int side = alongZ ? z : x;
              int row = flat ? z : y + 5;
              if (side < 0 || side > 3 || row < 0 || row > 4) return air;
              boolean edge = side == 0 || side == 3;
              boolean end = row == 0 || row == 4;
              assertFalse(edge && end, "optional corner");
              return edge || end ? frame : air;
            });
    return new Location(world, alongZ ? 0 : 1.4, flat ? -2 : -3.75, alongZ || flat ? 1.25 : 0);
  }

  @Test
  void horizontalAirSearchStopsAtTheLastRepresentableEdge() {
    var point = frame(true, false);
    when(type.getMaximumWidth()).thenReturn(Integer.MAX_VALUE);
    doAnswer(
            call -> {
              int z = call.getArgument(2);
              assertTrue(
                  Math.abs(z - point.getBlockZ()) <= 126, "read past the largest possible frame");
              return air;
            })
        .when(world)
        .getBlockAt(anyInt(), anyInt(), anyInt());
    assertNull(PortalFrame.horizontal(type, point));
    verify(world, times(127)).getBlockAt(anyInt(), anyInt(), anyInt());
    when(type.getMaximumWidth()).thenReturn(Integer.MIN_VALUE);
    assertNull(PortalFrame.horizontal(type, point));
    verify(world, atMost(128)).getBlockAt(anyInt(), anyInt(), anyInt());
  }

  @Test
  void validFrameReadsEveryNonCornerOnceRegardlessOfMaximumSize() {
    var point = frame(false, false);
    var detected = PortalGeometry.nullGeometry().getPortal(type, point, false);
    assertNotNull(detected);
    assertEquals(new Vector(0, -5, 0), detected.getMin());
    assertEquals(new Vector(3, -1, 0), detected.getMax());
    assertEquals(16, visited.size());
  }

  @Test
  void zAxisChecksTheWholeInteriorAndBothSizeLimits() {
    var point = frame(false, true);
    obstruction = new Vector(0, -2, 2);
    assertNull(PortalFrame.vertical(type, point, true, type::isPortalBlock));
    obstruction = null;
    visited.clear();
    when(type.getMaximumWidth()).thenReturn(3);
    assertNull(PortalFrame.vertical(type, point, true, type::isPortalBlock));
    visited.clear();
    when(type.getMaximumWidth()).thenReturn(4);
    when(type.getMinimumHeight()).thenReturn(6);
    assertNull(PortalFrame.vertical(type, point, true, type::isPortalBlock));
    visited.clear();
    when(type.getMinimumHeight()).thenReturn(5);
    assertNotNull(PortalFrame.vertical(type, point, true, type::isPortalBlock));
  }

  @Test
  void flatFramesUseWidthLimitsForBothAxes() {
    var point = frame(true, false);
    when(type.getMaximumHeight()).thenReturn(3);
    var detected = PortalFrame.horizontal(type, point);
    assertNotNull(detected);
    assertEquals(new Vector(3, -2, 4), detected.max());
    assertEquals(16, visited.size());
    visited.clear();
    when(type.getMaximumWidth()).thenReturn(4);
    assertNull(PortalFrame.horizontal(type, point));
  }

  @Test
  void incompleteFramesStopAtBuildLimits() {
    var point = frame(false, false);
    when(type.isPortalBlock(frame)).thenReturn(false);
    when(frame.getType()).thenReturn(Material.AIR);
    assertNull(PortalFrame.vertical(type, point, false, type::isPortalBlock));
    assertEquals(2, visited.size());
  }
}
