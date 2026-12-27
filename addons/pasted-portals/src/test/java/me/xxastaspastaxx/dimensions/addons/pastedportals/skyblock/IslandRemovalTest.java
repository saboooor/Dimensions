package me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock;

import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class IslandRemovalTest {
  private final World world = mock(World.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CompletePortal neighbour = mock(CompletePortal.class);
  private final CompletePortal corner = mock(CompletePortal.class);
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Location.class))).thenReturn(true);
    when(neighbour.getCenter()).thenReturn(new Location(world, 17.5, 65, 0));
    when(corner.getCenter()).thenReturn(new Location(world, -15.5, 220, -15.5));
    when(manager.getCompletePortals(world)).thenReturn(new ArrayList<>(List.of(neighbour, corner)));
    when(manager.getNearestPortals(any(), anyInt()))
        .thenAnswer(
            call -> {
              Location origin = call.getArgument(0);
              int radius = call.getArgument(1);
              var nearby = new ArrayList<CompletePortal>();
              for (var portal : List.of(neighbour, corner)) {
                if (portal.getCenter().distance(origin) <= radius) nearby.add(portal);
              }
              return nearby;
            });
  }

  @AfterEach
  void tearDown() {
    dimensions.close();
    bukkit.close();
  }

  @Test
  void iridiumDeletionDoesNotReachAcrossAnIslandBorder() {
    var island = mock(com.iridium.iridiumskyblock.database.Island.class);
    when(island.getHome()).thenReturn(new Location(world, 0, 65, 0));
    when(island.getMaximumPosition1(world)).thenReturn(new Location(world, -16, 0, -16));
    when(island.getMaximumPosition2(world)).thenReturn(new Location(world, 16, 256, 16));
    when(island.isInIsland(-16, -16)).thenReturn(true);
    var listener = mock(PastedIridium.class, CALLS_REAL_METHODS);
    listener.world = world;
    listener.onIslandDelete(island);
    verify(manager).removePortal(corner, CustomPortalDestroyCause.PLUGIN, null);
    verify(manager, never()).removePortal(eq(neighbour), any(), any());
  }

  @Test
  void bentoBoxIncludesIslandCornersRegardlessOfElevation() {
    var island = mock(world.bentobox.bentobox.database.objects.Island.class);
    when(island.getRange()).thenReturn(16);
    when(island.getCenter()).thenReturn(new Location(world, 0, 65, 0));
    when(island.getWorld()).thenReturn(world);
    when(island.inIslandSpace(-16, -16)).thenReturn(true);
    var listener = mock(PastedBentoBox.class, CALLS_REAL_METHODS);
    listener.onIslandDelete(island);
    verify(manager).removePortal(corner, CustomPortalDestroyCause.PLUGIN, null);
    verify(manager, never()).removePortal(eq(neighbour), any(), any());
  }

  @Test
  void staleWorkCannotRemovePortalsAfterAReload() {
    var plugin = mock(Dimensions.class);
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    var location = corner.getCenter();
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(location)).thenReturn(false);
    var tasks = new ArrayList<Runnable>();
    try (var scheduler = mockStatic(DimensionsScheduler.class)) {
      scheduler
          .when(() -> DimensionsScheduler.run(eq(plugin), eq(location), any()))
          .thenAnswer(
              call -> {
                tasks.add(call.getArgument(2));
                return null;
              });
      IslandPortals.remove(world, center -> center.equals(location));
      verify(manager, never()).removePortal(any(), any(), any());
      dimensions
          .when(Dimensions::getCompletePortalManager)
          .thenReturn(mock(CompletePortalManager.class));
      tasks.getFirst().run();
      verify(manager, never()).removePortal(any(), any(), any());
    }
  }
}
