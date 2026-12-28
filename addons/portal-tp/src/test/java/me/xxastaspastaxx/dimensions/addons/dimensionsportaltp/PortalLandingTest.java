package me.xxastaspastaxx.dimensions.addons.dimensionsportaltp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PortalLandingTest {
  private final World world = mock(World.class);
  private final WorldBorder border = mock(WorldBorder.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final PortalGeometry frame = mock(PortalGeometry.class);
  private final Location column = new Location(world, -15.5, 64, 4.5);
  private final Block feet = mock(Block.class), head = mock(Block.class), floor = mock(Block.class);
  private final BlockData support = mock(BlockData.class);

  @BeforeEach
  void setup() {
    when(portal.getPortalGeometry()).thenReturn(frame);
    when(portal.getCenter()).thenReturn(new Location(world, 3.5, 75, 4.5));
    when(frame.getMin()).thenReturn(new Vector(0, 63, 4));
    when(frame.getMax()).thenReturn(new Vector(6, 87, 4));
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
    when(world.isChunkLoaded(-1, 0)).thenReturn(true);
    when(world.getMinHeight()).thenReturn(-64);
    when(world.getMaxHeight()).thenReturn(320);
    var wall = mock(Block.class);
    when(wall.getType()).thenReturn(Material.STONE);
    when(world.getBlockAt(any(Location.class)))
        .thenAnswer(i -> i.<Location>getArgument(0).getBlockY() == 64 ? feet : wall);
    when(feet.getRelative(BlockFace.UP)).thenReturn(head);
    when(feet.getRelative(BlockFace.DOWN)).thenReturn(floor);
    when(feet.getType()).thenReturn(Material.AIR);
    when(head.getType()).thenReturn(Material.CAVE_AIR);
    when(floor.getType()).thenReturn(Material.STONE);
    when(floor.getBlockData()).thenReturn(support);
    when(support.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
  }

  @Test
  void columnsStartAtFloorHeightOutsideBothVerticalPlanesAndFlatFrames() {
    assertEquals(new Location(world, 3.5, 64, 9.5), PortalLanding.column(portal, 0));
    assertEquals(new Location(world, 3.5, 64, -0.5), PortalLanding.column(portal, 1));
    when(frame.iszAxis()).thenReturn(true);
    when(frame.getMin()).thenReturn(new Vector(3, 63, 0));
    when(frame.getMax()).thenReturn(new Vector(3, 87, 8));
    assertEquals(new Location(world, 8.5, 64, 4.5), PortalLanding.column(portal, 0));
    when(frame.iszAxis()).thenReturn(false);
    when(frame.getMax()).thenReturn(new Vector(6, 63, 40));
    assertEquals(42.5, PortalLanding.column(portal, 2).getZ());
    assertEquals(-1.5, PortalLanding.column(portal, 3).getZ());
    assertNull(PortalLanding.column(portal, 4));
  }

  @Test
  void needsClearHeadroomSupportedGroundAndNoOtherPortal() {
    assertEquals(column, PortalLanding.find(column, manager));
    when(head.getType()).thenReturn(Material.STONE);
    assertNull(PortalLanding.find(column, manager));
    when(head.getType()).thenReturn(Material.AIR);
    when(floor.getType()).thenReturn(Material.MAGMA_BLOCK);
    assertNull(PortalLanding.find(column, manager));
    when(floor.getType()).thenReturn(Material.STONE);
    when(support.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(false);
    assertNull(PortalLanding.find(column, manager));
    when(support.isFaceSturdy(BlockFace.UP, BlockSupport.FULL)).thenReturn(true);
    when(manager.getCompletePortal(column, false, false)).thenReturn(portal);
    assertNull(PortalLanding.find(column, manager));
    verify(feet, never()).setType(any());
    verify(floor, never()).setType(any());
  }

  @Test
  void neverReadsBlocksOutsideLoadedChunksTheBorderOrBuildBounds() {
    when(world.getMaxHeight()).thenReturn(61);
    assertNull(PortalLanding.find(column, manager));
    when(world.getMaxHeight()).thenReturn(320);
    when(border.isInside(any())).thenReturn(false);
    assertNull(PortalLanding.find(column, manager));
    when(border.isInside(any())).thenReturn(true);
    when(world.isChunkLoaded(-1, 0)).thenReturn(false);
    assertNull(PortalLanding.find(column, manager));
    verify(world, never()).getBlockAt(any(Location.class));
  }
}
