package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.Map;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import me.xxastaspastaxx.dimensions.settings.WorldConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ExitPlacementTest {
  private final World world = mock(World.class);
  private final WorldBorder border = mock(WorldBorder.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final PortalGeometry geometry = mock(PortalGeometry.class);
  private final CompletePortal origin = new CompletePortal(type, world, null);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final Map<Vector, Material> blocks = new HashMap<>();
  private final Material solid = mock(Material.class);
  private final int radius = DimensionsSettings.safeSpotSearchRadius;
  private final boolean allY = DimensionsSettings.safeSpotSearchAllY;
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsSettings> settings;
  private boolean supported = true;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    when(world.getName()).thenReturn("world");
    bukkit.when(() -> Bukkit.getWorld("world")).thenReturn(world);
    dimensions = mockStatic(Dimensions.class);
    settings = mockStatic(DimensionsSettings.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    settings
        .when(() -> DimensionsSettings.getWorldConfiguration(world))
        .thenReturn(new WorldConfiguration(-64, 320, 200));
    DimensionsSettings.safeSpotSearchRadius = 1;
    DimensionsSettings.safeSpotSearchAllY = false;
    when(world.getMinHeight()).thenReturn(-64);
    when(world.getMaxHeight()).thenReturn(320);
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
    when(manager.createExitOverlapTest(eq(world), any(), anyDouble())).thenReturn(box -> false);
    when(solid.isSolid()).thenReturn(true);
    when(world.getBlockAt(any(Location.class)))
        .thenAnswer(
            call -> {
              Location location = call.getArgument(0);
              return block(location.getBlockX(), location.getBlockY(), location.getBlockZ());
            });
    when(world.getBlockAt(anyInt(), anyInt(), anyInt()))
        .thenAnswer(call -> block(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
    when(type.getMaximumWidth()).thenReturn(14);
    when(type.getMaximumHeight()).thenReturn(15);
    when(geometry.getCenter()).thenReturn(new Vector(200, 65, 200));
    when(geometry.getPortalWidth(type)).thenReturn((byte) 3);
    when(geometry.getPortalHeight(type)).thenReturn((byte) 4);
    when(geometry.getExitSpan(type)).thenCallRealMethod();
    origin.portalGeometry = geometry;
    origin.setDestinationOverride(null, new Vector(0, 64, 0));
    PortalGeometry.setCustomGeometry(type, geometry);
  }

  private Block block(int x, int y, int z) {
    assertTrue(y >= -64 && y < 320, "illegal block height " + y);
    Block block = mock(Block.class);
    when(block.getType())
        .thenReturn(
            blocks.getOrDefault(new Vector(x, y, z), supported && y == 63 ? solid : Material.AIR));
    when(block.getRelative(any(BlockFace.class)))
        .thenAnswer(
            call -> {
              BlockFace face = call.getArgument(0);
              return block(x + face.getModX(), y + face.getModY(), z + face.getModZ());
            });
    return block;
  }

  @AfterEach
  void tearDown() {
    PortalGeometry.resetCustomGeometries();
    DimensionsSettings.safeSpotSearchRadius = radius;
    DimensionsSettings.safeSpotSearchAllY = allY;
    settings.close();
    dimensions.close();
    bukkit.close();
  }

  private void assertNoBuild() {
    assertNull(origin.getDestinationPortal(true, null, world));
    verify(geometry, never()).buildPortal(any(), any(), any());
  }

  @Test
  void skipsConstructionWhenTheGeneratedFrameCannotPassDetection() {
    when(type.getMinimumWidth()).thenReturn(5);
    assertNoBuild();
    when(type.getMinimumWidth()).thenReturn(3);
    when(type.getMaximumHeight()).thenReturn(4);
    assertNoBuild();
    doReturn(new Vector(4, 0, 14)).when(geometry).getExitSpan(type);
    assertNoBuild();
    verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
  }

  @Test
  void oversizedExitOffsetsNeverWrapIntoSmallFrames() {
    var real = new PortalGeometry(new Vector(0, 0, 0), new Vector(3, 4, 0));
    when(type.getFixedExitPortalWidth()).thenReturn(259);
    when(type.getFixedExitPortalHeight()).thenReturn(260);
    assertTrue(real.getPortalWidth(type) < 0);
    assertTrue(real.getPortalHeight(type) < 0);
    when(type.getFixedExitPortalWidth()).thenReturn(-1);
    when(type.getFixedExitPortalHeight()).thenReturn(127);
    assertEquals(3, real.getPortalWidth(type));
    assertEquals(127, real.getPortalHeight(type));
  }

  @Test
  void aClearRotatedSiteDoesNotAuthorizeAnObstructedFrame() {
    blocks.put(new Vector(2, 65, 0), solid);
    assertNoBuild();
  }

  @Test
  void noRawFallbackOnTopOfAnotherPortal() {
    when(manager.createExitOverlapTest(eq(world), any(), anyDouble())).thenReturn(box -> true);
    assertNoBuild();
  }

  @Test
  void topOfFrameMustBeBelowTheExclusiveWorldLimit() {
    origin.setDestinationOverride(null, new Vector(0, 316, 0));
    assertNoBuild();
  }

  @Test
  void smallBordersCannotInvertTheExitMarginOrMoveTheSearchPastTheOppositeEdge() {
    when(border.getCenter()).thenReturn(new Location(world, -12, 0, 21));
    when(border.getSize()).thenReturn(4.0);
    when(border.isInside(any()))
        .thenAnswer(
            call -> {
              Location point = call.getArgument(0);
              return Math.abs(point.getX() + 12) < 2 && Math.abs(point.getZ() - 21) < 2;
            });
    origin.setDestinationOverride(null, new Vector(150, 70, -350));
    assertEquals(new Location(world, -12, 70, 21), origin.getDestinationLocation(null, world));
    assertNoBuild();
  }

  @Test
  void clampingHonorsOffsetBordersAndPreservesFixedHeightAndInBoundsTargets() {
    when(border.getCenter()).thenReturn(new Location(world, -12, 0, 21));
    when(border.getSize()).thenReturn(100.0);
    when(border.isInside(any())).thenReturn(false);
    origin.setDestinationOverride(null, new Vector(-999, 72, 999));
    assertEquals(new Location(world, -56, 72, 65), origin.getDestinationLocation(null, world));
    when(border.isInside(any())).thenReturn(true);
    origin.setDestinationOverride(null, new Vector(-61, 60, 70));
    assertEquals(new Location(world, -61, 60, 70), origin.getDestinationLocation(null, world));
  }

  @Test
  void fullHeightSearchFindsTheOnlyValidFloorFromAboveOrBelowTheConfiguredBand() {
    DimensionsSettings.safeSpotSearchAllY = true;
    settings
        .when(() -> DimensionsSettings.getWorldConfiguration(world))
        .thenReturn(new WorldConfiguration(64, 69, 200));
    for (double y : new double[] {250.25, -18.75}) {
      origin.setDestinationOverride(null, new Vector(0, y, 0));
      origin.getDestinationPortal(true, null, world);
    }
    verify(geometry, times(2)).buildPortal(new Location(world, 0, 64.25, 0), world, type);
  }

  @Test
  void fullHeightSearchDoesNotBuildAFloatingExitAtAClampedHeight() {
    DimensionsSettings.safeSpotSearchAllY = true;
    supported = false;
    settings
        .when(() -> DimensionsSettings.getWorldConfiguration(world))
        .thenReturn(new WorldConfiguration(64, 69, 200));
    origin.setDestinationOverride(null, new Vector(0, 280, 0));
    assertNoBuild();
    verify(world, atLeastOnce()).getBlockAt(0, 64, 0);
  }

  @Test
  void nonBlockCoordinatesCannotWrapIntoAnExitCandidate() {
    DimensionsSettings.safeSpotSearchAllY = true;
    settings
        .when(() -> DimensionsSettings.getWorldConfiguration(world))
        .thenReturn(new WorldConfiguration(64, 69, 200));
    for (double y : new double[] {Double.MAX_VALUE, -Double.MAX_VALUE, Double.NaN}) {
      origin.setDestinationOverride(null, new Vector(0, y, 0));
      assertNoBuild();
    }
    verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
  }

  @Test
  void aLocalHeightSearchDoesNotJumpToAFarawayConfiguredBand() {
    settings
        .when(() -> DimensionsSettings.getWorldConfiguration(world))
        .thenReturn(new WorldConfiguration(64, 69, 200));
    origin.setDestinationOverride(null, new Vector(0, 280, 0));
    assertNoBuild();
    verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
  }

  @Test
  void worldBorderMustContainTheFarEndOfTheFrame() {
    when(border.isInside(any())).thenAnswer(call -> call.<Location>getArgument(0).getX() < 2);
    assertNoBuild();
  }

  @Test
  void zeroRadiusStillChecksForObstructions() {
    DimensionsSettings.safeSpotSearchRadius = 0;
    blocks.put(new Vector(1, 65, 0), solid);
    assertNoBuild();
  }

  @Test
  void floatingExitCanStillBuildAtAClearTarget() {
    supported = false;
    origin.getDestinationPortal(true, null, world);
    verify(geometry).buildPortal(any(), eq(world), eq(type));
  }

  @Test
  void thePlatformCannotReplaceAnExistingNonSolidBlock() {
    blocks.put(new Vector(1, 64, -1), mock(Material.class));
    assertNoBuild();
  }

  @Test
  void anObstructionOnTheZAxisPreventsConstruction() {
    when(geometry.iszAxis()).thenReturn(true);
    blocks.put(new Vector(0, 66, 2), solid);
    assertNoBuild();
  }

  @Test
  void aNearbyClearSiteCanStillBeUsed() {
    DimensionsSettings.safeSpotSearchRadius = 2;
    blocks.put(new Vector(1, 65, 0), solid);
    origin.getDestinationPortal(true, null, world);
    verify(geometry)
        .buildPortal(
            argThat(location -> location.getBlockZ() != 0 && location.getBlockY() == 64),
            eq(world),
            eq(type));
  }

  @Test
  void horizontalExitChecksTheEntireRectangleAndFloor() {
    doReturn(new Vector(3, 0, 6)).when(geometry).getExitSpan(type);
    blocks.put(new Vector(1, 63, 5), mock(Material.class));
    assertNoBuild();
    blocks.clear();
    blocks.put(new Vector(1, 65, 5), solid);
    assertNoBuild();
    blocks.clear();
    origin.getDestinationPortal(true, null, world);
    verify(geometry).buildPortal(any(), eq(world), eq(type));
    verify(geometry).getPortal(type, new Location(world, 1, 64, 1));
  }

  @Test
  void directArrivalUsesClearFeetAndHeadBlocksAboveTheSupport() {
    Location location = new Location(world, -0.8, 64.1, 3.5);
    assertEquals(
        new Location(world, -0.5, 64, 3.5),
        CompletePortalTeleporter.prepareLanding(origin, location));
    blocks.put(new Vector(-1, 64, 3), solid);
    assertEquals(
        new Location(world, -0.5, 65, 3.5),
        CompletePortalTeleporter.prepareLanding(origin, location));
    blocks.put(new Vector(-1, 66, 3), solid);
    assertNull(CompletePortalTeleporter.prepareLanding(origin, location));
    assertEquals(64.1, location.getY());
  }

  @Test
  void directArrivalNeverBuildsInAnOccupiedFloorOrOutsideWorldLimits() {
    Location location = new Location(world, 3, 64, 2);
    blocks.put(new Vector(3, 63, 2), mock(Material.class));
    assertNull(CompletePortalTeleporter.prepareLanding(origin, location));
    location.setY(-64);
    assertNull(CompletePortalTeleporter.prepareLanding(origin, location));
    location.setY(319);
    assertNull(CompletePortalTeleporter.prepareLanding(origin, location));
    location.setY(64);
    blocks.clear();
    when(border.isInside(any())).thenReturn(false);
    assertNull(CompletePortalTeleporter.prepareLanding(origin, location));
  }

  @Test
  void aDirectArrivalCannotPlaceSupportInsideAnotherActivePortal() {
    var floor = mock(Block.class);
    var point = new Location(world, 0, 63, 0);
    when(floor.getLocation()).thenReturn(point);
    when(floor.getType()).thenReturn(Material.LIGHT);
    var feet = block(0, 64, 0);
    when(feet.getRelative(BlockFace.DOWN)).thenReturn(floor);
    doReturn(feet).when(world).getBlockAt(any(Location.class));
    when(type.getOutsideMaterial()).thenReturn(solid);
    when(manager.getCompletePortal(eq(point), anyBoolean(), anyBoolean()))
        .thenReturn(mock(CompletePortal.class));
    assertNull(CompletePortalTeleporter.prepareLanding(origin, new Location(world, 0.5, 64, 0.5)));
    verify(floor, never()).setType(any());
  }

  @Test
  void directArrivalBuildsOnlyBelowClearSpace() {
    var floor = mock(Block.class);
    when(floor.getType()).thenReturn(Material.AIR);
    var feet = block(0, 64, 0);
    when(feet.getRelative(BlockFace.DOWN)).thenReturn(floor);
    doReturn(feet).when(world).getBlockAt(any(Location.class));
    when(type.getOutsideMaterial()).thenReturn(solid);
    Location target = new Location(world, 0.6, 64, 0.6);
    blocks.put(new Vector(0, 65, 0), solid);
    assertNull(CompletePortalTeleporter.prepareLanding(origin, target));
    verify(floor, never()).setType(any());
    blocks.clear();
    assertEquals(
        new Location(world, 0.5, 64, 0.5), CompletePortalTeleporter.prepareLanding(origin, target));
    verify(floor).setType(solid);
  }
}
