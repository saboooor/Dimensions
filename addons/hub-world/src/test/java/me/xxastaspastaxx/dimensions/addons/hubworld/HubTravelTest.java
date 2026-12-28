package me.xxastaspastaxx.dimensions.addons.hubworld;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class HubTravelTest {
  private final DimensionsHubWorld addon = new DimensionsHubWorld();
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final World home = mock(World.class);
  private final World lobby = mock(World.class);
  private final Player player = mock(Player.class);
  private final UUID id = UUID.randomUUID();
  private final String key = "HUBRETURN-" + id;
  private final CompletePortal origin = portal(home, 0);
  private final CompletePortal first = portal(lobby, 10);
  private final CompletePortal second = portal(lobby, 20);
  private final List<Consumer<Boolean>> results = new ArrayList<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;

  private CompletePortal portal(World world, int x) {
    var geom =
        PortalGeometry.nullGeometry()
            .createGeometry(new Vector(x, 60, 0), new Vector(x + 4, 65, 0));
    return new CompletePortal(type, world, geom);
  }

  @BeforeEach
  void setUp() {
    when(player.getUniqueId()).thenReturn(id);
    when(home.getName()).thenReturn("home");
    when(lobby.getName()).thenReturn("lobby");
    dimensions = mockStatic(Dimensions.class);
    bukkit = mockStatic(Bukkit.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    bukkit.when(() -> Bukkit.getWorld("home")).thenReturn(home);
    bukkit.when(() -> Bukkit.getWorld("lobby")).thenReturn(lobby);
    for (var portal : List.of(origin, first, second)) {
      when(manager.getCompletePortal(portal.getCenter(), false, false)).thenReturn(portal);
    }
  }

  @AfterEach
  void tearDown() {
    bukkit.close();
    dimensions.close();
    DimensionsHubWorld.setOption(type, "hubWorld", null);
    DimensionsHubWorld.setOption(type, "hubPortals", null);
    DimensionsHubWorld.setOption(type, "hubPortalsMode", null);
  }

  private CustomPortalUseEvent trip(CompletePortal from) {
    results.clear();
    var event = new CustomPortalUseEvent(from, player, first, results);
    addon.onPortalUse(event);
    return event;
  }

  private void configure(String mode, String... entries) {
    var config = new YamlConfiguration();
    config.set("Addon.Hub.Portals.Mode", mode);
    config.set("Addon.Hub.Portals.List", List.of(entries));
    addon.registerPortal(config, type);
  }

  private String position(CompletePortal portal) {
    return DimensionsUtils.locationToString(portal.getCenter(), ",");
  }

  @Test
  void namedHubSavesAndConsumesReturnsOnlyAfterSuccessfulTravel() {
    DimensionsHubWorld.setOption(type, "hubWorld", "lobby");
    when(manager.getCompletePortals(type, lobby)).thenReturn(new ArrayList<>(List.of(first)));
    var outward = trip(origin);
    assertSame(first, outward.getDestinationPortal());
    assertFalse(outward.shouldLinkDestination(first));
    results.getFirst().accept(false);
    assertNull(first.getTag(key));
    trip(origin).setDestinationPortal(second);
    results.getFirst().accept(true);
    assertNull(first.getTag(key));
    trip(origin);
    results.getFirst().accept(true);
    assertEquals(position(origin), first.getTag(key));
    assertSame(origin, trip(first).getDestinationPortal());
    results.getFirst().accept(false);
    assertEquals(position(origin), first.getTag(key));
    trip(first);
    results.getFirst().accept(true);
    assertNull(first.getTag(key));
    assertTrue(trip(first).isCancelled());
  }

  @Test
  void listRoutesOnlyToLitHubsAndKeepsReturnsAfterOneBreaks() {
    configure(
        "firstToLast",
        "bad",
        "missing,1,2,3",
        "lobby,1,,",
        "lobby,NaN,0,0",
        position(first),
        position(second),
        "lobby,100,61,0");
    assertSame(first, trip(origin).getDestinationPortal());
    results.getFirst().accept(true);
    assertSame(origin, trip(second).getDestinationPortal());
    results.getFirst().accept(false);
    addon.postPortalBreak(new CustomPortalBreakEvent(first, CustomPortalDestroyCause.PLUGIN, null));
    when(manager.getCompletePortal(first.getCenter(), false, false)).thenReturn(null);
    assertEquals(position(origin), second.getTag(key));
    assertSame(origin, trip(second).getDestinationPortal());
    assertSame(second, trip(origin).getDestinationPortal());
  }

  @Test
  void returnCompletingAfterTheStorageHubBreaksConsumesTheMigratedRecord() {
    configure("firstToLast", position(first), position(second));
    trip(origin);
    results.getFirst().accept(true);
    assertSame(origin, trip(second).getDestinationPortal());
    addon.postPortalBreak(new CustomPortalBreakEvent(first, CustomPortalDestroyCause.PLUGIN, null));
    when(manager.getCompletePortal(first.getCenter(), false, false)).thenReturn(null);
    results.getFirst().accept(true);
    assertNull(second.getTag(key));
    assertTrue(trip(second).isCancelled());
  }

  @Test
  void randomSelectionSkipsDeadEntriesAndStopsWhenThereAreNoHubs() {
    configure("random", "lobby,0,62,0", position(first), "unloaded,0,0,0");
    assertSame(first, trip(origin).getDestinationPortal());
    first.setTag(key, "malformed");
    assertTrue(trip(first).isCancelled());
    when(manager.getCompletePortal(first.getCenter(), false, false)).thenReturn(null);
    assertTrue(trip(origin).isCancelled());
    assertTrue(results.isEmpty());
  }

  @Test
  void aDifferentPortalTypeDoesNotPreventHubIgnition() {
    DimensionsHubWorld.setOption(type, "hubWorld", "lobby");
    when(manager.getCompletePortals(lobby)).thenReturn(new ArrayList<>(List.of(second)));
    var event = new CustomPortalIgniteEvent(first, CustomPortalIgniteCause.LOAD_PORTAL, null, null);
    addon.onPortalIgnite(event);
    assertFalse(event.isCancelled());
    when(manager.getCompletePortals(type, lobby)).thenReturn(new ArrayList<>(List.of(second)));
    addon.onPortalIgnite(event);
    assertTrue(event.isCancelled());
  }
}
