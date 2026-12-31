package me.xxastaspastaxx.dimensions.completePortal;

import static me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause.PLUGIN;
import static me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause.LOAD_PORTAL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalLookupTest {
  private final World world = mock(World.class);
  private final WorldBorder border = mock(WorldBorder.class);
  private final World other = mock(World.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final PluginManager events = mock(PluginManager.class);
  private CompletePortalManager manager;
  private MockedStatic<Bukkit> bukkit;

  @BeforeEach
  void setup() {
    when(world.getWorldBorder()).thenReturn(border);
    when(border.isInside(any())).thenReturn(true);
    when(type.isEnabled()).thenReturn(true);
    try (var ignored = mockConstruction(CompletePortalLoader.class)) {
      manager = new CompletePortalManager(null);
    }
    bukkit = mockStatic(Bukkit.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(events);
  }

  @AfterEach
  void close() {
    bukkit.close();
  }

  private CompletePortal portal(World w, int start, int end, int z) {
    var portal = mock(CompletePortal.class);
    var geometry = new PortalGeometry(new Vector(start, 60, z), new Vector(end, 65, z));
    when(portal.getCustomPortal()).thenReturn(type);
    when(portal.getWorld()).thenReturn(w);
    when(portal.getPortalGeometry()).thenReturn(geometry);
    when(portal.isInsidePortal(any(), anyBoolean(), anyBoolean()))
        .thenAnswer(
            call -> {
              Location point = call.getArgument(0);
              return point.getWorld() == w
                  && geometry.isInside(point, call.getArgument(1), call.getArgument(2));
            });
    when(portal.isInChunk(w, geometry.getCenter().getBlockX() >> 4, z >> 4)).thenReturn(true);
    return portal;
  }

  private void register(CompletePortal portal) {
    assertSame(portal, manager.createNew(portal, null, LOAD_PORTAL, null));
  }

  private CompletePortal shapedPortal(Vector min, Vector max) {
    var candidate = mock(CompletePortal.class);
    var shape = new PortalGeometry(min, max);
    when(candidate.getCustomPortal()).thenReturn(type);
    when(candidate.getWorld()).thenReturn(world);
    when(candidate.getCenter()).thenReturn(shape.getCenter().toLocation(world));
    when(candidate.getPortalGeometry()).thenReturn(shape);
    return candidate;
  }

  @Test
  void nearestCreatesACenterOnlyForAcceptedCandidatesAndKeepsPredicateOrder() {
    var remote = portal(other, 0, 4, 0);
    var distant = shapedPortal(new Vector(4000, 60, 0), new Vector(4004, 65, 0));
    var local = shapedPortal(new Vector(10, 60, 0), new Vector(14, 65, 0));
    var sample = portal(world, 0, 4, 0);
    register(remote);
    register(distant);
    register(local);
    clearInvocations(remote, distant, local);
    var position = new Location(world, 0, 70, 0);
    var seen = new ArrayList<CompletePortal>();
    assertSame(
        local,
        manager.getNearestPortal(
            position,
            sample,
            1,
            false,
            false,
            candidate -> {
              seen.add(candidate);
              return candidate != distant;
            }));
    assertEquals(List.of(distant, local), seen);
    verify(remote, never()).getCenter();
    verify(distant, never()).getCenter();
    verify(local).getCenter();
    assertSame(local, manager.getNearestPortal(position, type));
    verify(remote, never()).getCenter();
    verify(distant).getCenter();
    verify(local, times(2)).getCenter();
  }

  @Test
  void anExcludedCloserFrameCannotHideAUsablePortalInEitherSearch() {
    var sample = shapedPortal(new Vector(-2, 60, 0), new Vector(2, 65, 0));
    var excluded = shapedPortal(new Vector(1, 60, 0), new Vector(5, 65, 0));
    var inside = shapedPortal(new Vector(-12, 60, 0), new Vector(-8, 65, 0));
    register(excluded);
    register(inside);
    when(border.isInside(any())).thenAnswer(call -> call.<Location>getArgument(0).getX() < 3);
    var point = sample.getCenter();
    assertSame(inside, manager.getNearestPortal(point, sample, 1, true, true));
    assertSame(inside, manager.getNearestPortal(point, type));
    doReturn(false).when(border).isInside(any());
    assertNull(manager.getNearestPortal(point, sample, 1, false, false));
    assertNull(manager.getNearestPortal(point, type));
    // A border change must not remove any entrances.
    when(border.isInside(any())).thenReturn(true);
    assertSame(excluded, manager.getNearestPortal(point, type));
  }

  @Test
  void aBrokenEntranceCannotWinOverALiveOne() {
    var stale = shapedPortal(new Vector(0, 60, 0), new Vector(4, 65, 0));
    var usable = shapedPortal(new Vector(10, 60, 0), new Vector(14, 65, 0));
    register(stale);
    register(usable);
    var point = stale.getCenter();
    when(stale.isBroken()).thenReturn(true);
    assertSame(usable, manager.getNearestPortal(point, type));
  }

  @Test
  void sameAxisDistinguishesFloorPortalsFromBothVerticalPlanes() {
    var min = new Vector(0, 64, 0);
    var horizontal = shapedPortal(min, new Vector(4, 64, 6));
    var verticalX = shapedPortal(min, new Vector(4, 70, 0));
    var verticalZ = shapedPortal(min, new Vector(0, 70, 4));
    register(horizontal);
    var at = horizontal.getCenter();
    assertNull(manager.getNearestPortal(at, verticalX, 1, true, false));
    assertNull(manager.getNearestPortal(at, verticalZ, 1, true, false));
    assertSame(horizontal, manager.getNearestPortal(at, verticalX, 1, false, false));
    register(verticalX);
    assertSame(verticalX, manager.getNearestPortal(at, verticalZ, 1, false, true));
    assertNull(manager.getNearestPortal(at, verticalZ, 1, true, true));
  }

  @Test
  void sameSizeChecksTheDepthOfRectangularHorizontalPortals() {
    var sample = shapedPortal(new Vector(0, 64, 0), new Vector(4, 64, 8));
    var shortPortal = shapedPortal(new Vector(0, 64, 0), new Vector(4, 64, 4));
    var exact = shapedPortal(new Vector(10, 64, 1), new Vector(14, 64, 9));
    register(shortPortal);
    register(exact);
    var at = sample.getCenter();
    assertSame(exact, manager.getNearestPortal(at, sample, 1, true, true));
    assertSame(shortPortal, manager.getNearestPortal(at, sample, 1, true, false));
  }

  @Test
  void membershipTracksRegistrationAndRemovalAcrossFallbackTransitions() {
    var local = portal(world, 0, 4, 0);
    var otherPortal = portal(world, 0, 4, 0);
    var huge = portal(other, -20_000_000, 20_000_000, 0);
    assertFalse(manager.isRegistered(null));
    assertFalse(manager.isRegistered(local));
    register(local);
    assertTrue(manager.isRegistered(local));
    assertFalse(manager.isRegistered(otherPortal));
    register(huge);
    assertTrue(manager.isRegistered(huge));
    assertTrue(manager.isRegistered(local));
    assertFalse(manager.isRegistered(otherPortal));
    assertTrue(manager.removePortal(huge, PLUGIN, null));
    assertFalse(manager.isRegistered(huge));
    assertTrue(manager.isRegistered(local));
    assertTrue(manager.removePortal(local, PLUGIN, null));
    assertFalse(manager.isRegistered(local));
  }

  @Test
  void queriesOnlyTestShapesInTheSameWorldAndChunk() {
    var far = portal(world, 48, 65, 0);
    var foreign = portal(other, 0, 5, 0);
    var local = portal(world, 0, 5, 0);
    register(far);
    register(foreign);
    register(local);
    clearInvocations(far, foreign);
    assertNull(manager.getCompletePortal(new Location(world, 32, 62, 0), true, true));
    assertSame(local, manager.getCompletePortal(new Location(world, 1, 62, 0), false, false));
    assertEquals(
        List.of(local), manager.getCompletePortals(new Location(world, 1, 62, 0), false, false));
    assertEquals(List.of(local), manager.getCompletePortals(world, 0, 0));
    verify(far, never()).isInsidePortal(any(), anyBoolean(), anyBoolean());
    verify(foreign, never()).isInsidePortal(any(), anyBoolean(), anyBoolean());
    verify(far, never()).isInChunk(any(), anyInt(), anyInt());
  }

  @Test
  void crossingZeroPreservesOrderAndCornerFlagsButChunkDrawUsesTheCenter() {
    var first = portal(world, -19, 19, -17);
    var second = portal(world, -18, 20, -17);
    register(first);
    register(second);
    var corner = new Location(world, -18.75, 60, -16.1);
    assertNull(manager.getCompletePortal(corner, true, false));
    assertSame(first, manager.getCompletePortal(corner, true, true));
    for (int x = -17; x <= 18; x++) {
      var point = new Location(world, x, 62, -17);
      assertSame(first, manager.getCompletePortal(point, false, false));
      assertEquals(List.of(first, second), manager.getCompletePortals(point, false, false));
    }
    assertTrue(manager.getCompletePortals(world, -2, -2).isEmpty());
    assertEquals(List.of(first, second), manager.getCompletePortals(world, 0, -2));
    assertTrue(manager.removePortal(first, PLUGIN, null));
    assertNull(manager.getCompletePortal(corner, true, true));
    assertSame(second, manager.getCompletePortal(new Location(world, 17, 62, -17), false, false));
  }

  @Test
  void replacementAndFailedFillsLeaveNoGhostEntries() {
    var original = portal(world, 0, 4, 0);
    var replacement = portal(world, 100, 104, 0);
    var fail = portal(world, 200, 204, 0);
    doAnswer(
            call -> {
              CustomPortalIgniteEvent event = call.getArgument(0);
              if (event.getCompletePortal() == original) event.replaceCompletePortal(replacement);
              return null;
            })
        .when(events)
        .callEvent(any(CustomPortalIgniteEvent.class));
    assertSame(replacement, manager.createNew(original, null, LOAD_PORTAL, null));
    assertNull(manager.getCompletePortal(new Location(world, 1, 62, 0), false, false));
    assertSame(
        replacement, manager.getCompletePortal(new Location(world, 101, 62, 0), false, false));
    doThrow(new IllegalStateException()).when(fail).fill((Player) null);
    assertThrows(IllegalStateException.class, () -> register(fail));
    assertNull(manager.getCompletePortal(new Location(world, 201, 62, 0), false, false));
    assertFalse(manager.isRegistered(original));
    assertTrue(manager.isRegistered(replacement));
    assertFalse(manager.isRegistered(fail));
    assertEquals(List.of(replacement), manager.getCompletePortals());
  }

  @Test
  void anOversizedCustomShapeFallsBackWithoutAllocatingEveryChunk() {
    var huge = portal(world, -20_000_000, 20_000_000, 0);
    register(huge);
    assertSame(
        huge, manager.getCompletePortal(new Location(world, -16_000_000, 62, 0), false, false));
    assertTrue(manager.removePortal(huge, PLUGIN, null));
    assertTrue(manager.getCompletePortals().isEmpty());
  }
}
