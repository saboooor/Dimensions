package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.listener.PortalListener;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

class PortalWorldLoadTest {
  @TempDir Path directory;
  private final Dimensions plugin = mock(Dimensions.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final PortalGeometry template = mock(PortalGeometry.class);
  private final PluginManager events = mock(PluginManager.class);
  private final Queue<Runnable> regions = new ArrayDeque<>();
  private final Queue<Runnable> globals = new ArrayDeque<>();
  private final Map<String, World> loaded = new HashMap<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduler;
  private CompletePortalManager manager;
  private PortalListener listener;
  private Path file;

  @BeforeEach
  void setUp() {
    file = directory.resolve("savedPortals.json");
    manager = new CompletePortalManager(plugin, new CompletePortalLoader(file));
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    when(plugin.isEnabled()).thenReturn(true);
    when(type.isEnabled()).thenReturn(true);
    when(type.getPortalId()).thenReturn("gate");
    var definitions = mock(CustomPortalManager.class);
    when(definitions.getCustomPortal("gate")).thenReturn(type);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    dimensions.when(Dimensions::getCustomPortalManager).thenReturn(definitions);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    bukkit = mockStatic(Bukkit.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(events);
    bukkit
        .when(() -> Bukkit.getWorld(anyString()))
        .thenAnswer(call -> loaded.get(call.<String>getArgument(0)));
    PortalGeometry.setCustomGeometry(type, template);
    when(template.getPortal(eq(type), any(Location.class)))
        .thenReturn(new PortalGeometry(new Vector(0, 60, 0), new Vector(3, 64, 0)));
    scheduler = mockStatic(DimensionsScheduler.class);
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Runnable.class)))
        .thenAnswer(
            call -> {
              globals.add(call.getArgument(1));
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Location.class), any(Runnable.class)))
        .thenAnswer(
            call -> {
              regions.add(call.getArgument(2));
              return mock(ScheduledTask.class);
            });
    listener = new PortalListener(plugin);
  }

  @AfterEach
  void close() {
    PortalGeometry.resetCustomGeometries();
    scheduler.close();
    bukkit.close();
    dimensions.close();
  }

  private World world(String name) {
    var world = mock(World.class);
    when(world.getName()).thenReturn(name);
    loaded.put(name, world);
    return world;
  }

  private void announce(World world) {
    listener.onWorldLoad(new WorldLoadEvent(world));
  }

  private void unload(World world) {
    listener.onWorldUnload(new WorldUnloadEvent(world));
    loaded.remove(world.getName(), world);
    while (!globals.isEmpty()) globals.remove().run();
  }

  private JsonObject row(String world, String peer) {
    var row = new JsonObject();
    row.addProperty("customPortal", "gate");
    row.addProperty("world", world);
    row.addProperty("centerX", 2);
    row.addProperty("centerY", 62.5);
    row.addProperty("centerZ", 0.5);
    row.addProperty("portalTags", "{\"owner\":\"alex\"}");
    if (peer != null) {
      row.addProperty("linkedPortalWorld", peer);
      row.addProperty("linkedPortalCenterX", 2);
      row.addProperty("linkedPortalCenterY", 62.5);
      row.addProperty("linkedPortalCenterZ", 0.5);
    }
    return row;
  }

  private void start(JsonObject... rows) throws IOException {
    var data = new JsonArray();
    for (var row : rows) data.add(row);
    Files.writeString(file, data.toString());
    manager.loadAll();
  }

  private JsonArray saved() throws IOException {
    manager.save(false);
    return JsonParser.parseString(Files.readString(file)).getAsJsonArray();
  }

  @Test
  void onlyMatchingLateWorldRestoresOnceAndKeepsOtherRows() throws IOException {
    var waiting = row("islands", null);
    var other = row("caves", null);
    start(waiting, other);
    assertTrue(regions.isEmpty());
    announce(world("elsewhere"));
    assertTrue(regions.isEmpty());
    World islands = world("islands");
    announce(islands);
    announce(islands);
    assertEquals(1, regions.size());
    assertEquals(waiting, saved().get(0));
    regions.remove().run();
    assertEquals(1, manager.getCompletePortals().size());
    var portal = manager.getCompletePortals().getFirst();
    assertSame(islands, portal.getWorld());
    assertEquals("alex", portal.getTag("owner"));
    var data = saved();
    assertEquals(2, data.size());
    assertEquals(other, data.get(0));
    assertEquals("islands", data.get(1).getAsJsonObject().get("world").getAsString());
    regions.clear();
    announce(islands);
    assertTrue(regions.isEmpty());
    verify(events).callEvent(any(CustomPortalIgniteEvent.class));
  }

  @Test
  void replacingAnAlreadyActiveWorldRestoresTheFrameAndCurrentTagsExactlyOnce() throws IOException {
    var first = world("caves");
    start(row("caves", null));
    regions.remove().run();
    var old = manager.getCompletePortals(first).getFirst();
    old.setTag("owner", "sam");
    var lateFill = regions.remove();
    var replacement = world("caves");
    announce(replacement);
    announce(replacement);
    assertFalse(manager.isRegistered(old));
    assertTrue(old.isBroken());
    assertNull(manager.getCompletePortal(old.getCenter(), false, false));
    assertEquals(1, saved().size());
    assertEquals(1, regions.size());
    lateFill.run();
    verify(first, never())
        .getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble(), any());
    regions.remove().run();
    var restored = manager.getCompletePortals(replacement).getFirst();
    assertNotSame(old, restored);
    assertEquals("sam", restored.getTag("owner"));
    assertEquals(1, manager.getCompletePortals().size());
    assertEquals(1, saved().size());
  }

  @Test
  void replacingAnActiveWorldReconnectsItsSurvivingPartner() throws IOException {
    var sky = world("sky");
    var caves = world("caves");
    start(row("sky", "caves"), row("caves", "sky"));
    regions.remove().run();
    regions.remove().run();
    var a = manager.getCompletePortals(sky).getFirst();
    var old = manager.getCompletePortals(caves).getFirst();
    assertSame(old, a.getLinkedPortal());
    regions.clear();
    var replacement = world("caves");
    announce(replacement);
    assertNull(a.getLinkedPortal());
    var data = saved();
    assertEquals(2, data.size());
    for (var element : data) assertTrue(element.getAsJsonObject().has("linkedPortalWorld"));
    regions.remove().run();
    var b = manager.getCompletePortals(replacement).getFirst();
    assertSame(b, a.getLinkedPortal());
    assertSame(a, b.getLinkedPortal());
    assertTrue(old.isBroken());
  }

  @Test
  void cancelledUnloadDoesNotRetireActivePortals() throws IOException {
    var first = world("sky");
    start(row("sky", null));
    regions.remove().run();
    var active = manager.getCompletePortals(first).getFirst();
    listener.onWorldUnload(new WorldUnloadEvent(first));
    globals.remove().run();
    assertTrue(manager.isRegistered(active));
    assertFalse(active.isBroken());
  }

  @Test
  void unloadingReleasesReservationsWithoutNeedingTheRetiredRegion() throws IOException {
    var first = world("sky");
    start(row("sky", null));
    regions.remove().run();
    regions.clear();
    var active = manager.getCompletePortals(first).getFirst();
    var actor = mock(Entity.class);
    var attempt = new CompletePortalTeleporter.Attempt(active, actor);
    var results = new ArrayList<Boolean>();
    attempt.results.add(results::add);
    active.queue.put(actor, attempt);
    assertTrue(attempt.startWaiting());
    active.pushToHold(mock(Entity.class));
    unload(first);
    assertEquals(List.of(false), results);
    assertTrue(active.hold.isEmpty());
    assertTrue(active.queue.isEmpty());
    assertTrue(manager.getCompletePortals().isEmpty());
    assertTrue(regions.isEmpty());
    verify(events, never()).callEvent(any(CustomPortalBreakEvent.class));
    assertEquals(1, saved().size());
  }

  @Test
  void bothWorldsMayUnloadAndReturnInReverseOrder() throws IOException {
    var first = world("sky");
    var second = world("caves");
    start(row("sky", "caves"), row("caves", "sky"));
    regions.remove().run();
    regions.remove().run();
    regions.clear();
    unload(first);
    unload(second);
    assertTrue(manager.getCompletePortals().isEmpty());
    var rows = saved();
    assertEquals(2, rows.size());
    for (var element : rows) assertTrue(element.getAsJsonObject().has("linkedPortalWorld"));
    var caves = world("caves");
    announce(caves);
    regions.remove().run();
    regions.clear();
    var sky = world("sky");
    announce(sky);
    regions.remove().run();
    var a = manager.getCompletePortals(caves).getFirst();
    var b = manager.getCompletePortals(sky).getFirst();
    assertSame(b, a.getLinkedPortal());
    assertSame(a, b.getLinkedPortal());
    assertEquals(2, saved().size());
  }

  @Test
  void activeAddonsReleaseEachWorldOnlyOnceEvenIfAnotherAddonFails() throws IOException {
    var addons = mock(DimensionsAddonManager.class);
    var failed = mock(DimensionsAddon.class);
    var owner = mock(DimensionsAddon.class);
    dimensions.when(Dimensions::getAddonManager).thenReturn(addons);
    when(addons.getActiveAddons()).thenReturn(List.of(failed, owner));
    doThrow(new IllegalStateException("failed cleanup")).when(failed).onPortalUnload(any(), any());
    var first = world("sky");
    var second = world("caves");
    start(row("sky", "caves"), row("caves", "sky"));
    regions.remove().run();
    regions.remove().run();
    var retired = manager.getCompletePortals(first).getFirst();
    var peer = manager.getCompletePortals(second).getFirst();
    unload(first);
    unload(first);
    verify(failed).onPortalUnload(retired, peer);
    verify(owner).onPortalUnload(retired, peer);
    verifyNoMoreInteractions(owner);
    assertFalse(peer.isBroken());
    assertEquals(2, saved().size());
  }

  @Test
  void anUnloadedPartnerCannotReclaimANewLink() throws IOException {
    var sky = world("sky");
    var caves = world("caves");
    var forest = world("forest");
    start(row("sky", "caves"), row("caves", "sky"), row("forest", null));
    regions.remove().run();
    regions.remove().run();
    regions.remove().run();
    regions.clear();
    unload(caves);
    var a = manager.getCompletePortals(sky).getFirst();
    var c = manager.getCompletePortals(forest).getFirst();
    assertTrue(PortalLinks.connect(a, c));
    assertFalse(saved().get(0).getAsJsonObject().has("linkedPortalWorld"));
    var replacement = world("caves");
    announce(replacement);
    regions.remove().run();
    assertNull(manager.getCompletePortals(replacement).getFirst().getLinkedPortal());
    assertSame(c, a.getLinkedPortal());
    assertSame(a, c.getLinkedPortal());
  }

  @Test
  void missingFramesAfterWorldReplacementAreForgotten() throws IOException {
    var first = world("sky");
    start(row("sky", null));
    regions.remove().run();
    regions.clear();
    unload(first);
    when(template.getPortal(eq(type), any(Location.class))).thenReturn(null);
    announce(world("sky"));
    regions.remove().run();
    assertTrue(manager.getCompletePortals().isEmpty());
    assertEquals(0, saved().size());
  }

  @Test
  void aReplacedWorldSkipsOldGeometryEvenIfItsTaskRunsAfterTheNewLoad() throws IOException {
    var retired = world("caves");
    start(row("caves", null));
    var stale = regions.remove();
    var replacement = world("caves");
    announce(replacement);
    announce(retired);
    stale.run();
    verifyNoInteractions(template);
    assertEquals(1, regions.size());
    regions.remove().run();
    assertSame(replacement, manager.getCompletePortals().getFirst().getWorld());
  }

  @Test
  void aWorldThatDisappearsDuringFrameLookupKeepsItsRow() throws IOException {
    var row = row("dream", null);
    world("dream");
    start(row);
    when(template.getPortal(eq(type), any()))
        .thenAnswer(
            call -> {
              loaded.remove("dream");
              return null;
            });
    regions.remove().run();
    assertEquals(row, saved().get(0));
    assertTrue(manager.getCompletePortals().isEmpty());
  }

  @Test
  void reloadInvalidatesTheFormerTaskBeforeExaminingBlocks() throws IOException {
    var world = world("forest");
    start(row("forest", null));
    manager.save(true);
    regions.remove().run();
    announce(world);
    assertTrue(regions.isEmpty());
    verifyNoInteractions(template);
  }

  @Test
  void reciprocalLinksResolveWhenTheSecondWorldAppearsAfterAnotherSave() throws IOException {
    var first = world("overworld");
    start(row("overworld", "dungeon"), row("dungeon", "overworld"));
    regions.remove().run();
    var a = manager.getCompletePortals(first).getFirst();
    assertNull(a.getLinkedPortal());
    saved();
    regions.clear();
    var second = world("dungeon");
    announce(second);
    regions.remove().run();
    var b = manager.getCompletePortals(second).getFirst();
    assertSame(b, a.getLinkedPortal());
    assertSame(a, b.getLinkedPortal());
    var data = saved();
    assertEquals(2, data.size());
    assertEquals("dungeon", data.get(0).getAsJsonObject().get("linkedPortalWorld").getAsString());
    assertEquals("overworld", data.get(1).getAsJsonObject().get("linkedPortalWorld").getAsString());
  }

  private void restart() {
    regions.clear();
    manager = new CompletePortalManager(plugin, new CompletePortalLoader(file));
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    manager.loadAll();
  }

  @Test
  void restartDuringPartialRestoreCanLoadTheFormerlyMissingSideFirst() throws IOException {
    var first = world("sky");
    start(row("sky", "nether"), row("nether", "sky"));
    regions.remove().run();
    var data = saved();
    assertEquals("nether", data.get(1).getAsJsonObject().get("linkedPortalWorld").getAsString());
    var second = world("nether");
    restart();
    assertEquals(2, regions.size());
    regions.remove().run();
    regions.remove().run();
    var a = manager.getCompletePortals(first).getFirst();
    var b = manager.getCompletePortals(second).getFirst();
    assertSame(a, b.getLinkedPortal());
    assertSame(b, a.getLinkedPortal());
  }

  @Test
  void aMissingFrameStopsPreservingThePreviousReturnLink() throws IOException {
    world("sky");
    start(row("sky", "nether"), row("nether", "sky"));
    regions.remove().run();
    assertTrue(saved().get(1).getAsJsonObject().has("linkedPortalWorld"));
    regions.clear();
    var nether = world("nether");
    when(template.getPortal(eq(type), any(Location.class))).thenReturn(null);
    announce(nether);
    regions.remove().run();
    var data = saved();
    assertEquals(1, data.size());
    assertFalse(data.get(0).getAsJsonObject().has("linkedPortalWorld"));
  }

  @Test
  void aWaitingLinkCannotSupersedeANewPair() throws IOException {
    var first = world("sky");
    var third = world("forest");
    start(row("sky", "nether"), row("nether", "sky"), row("forest", null));
    regions.remove().run();
    regions.remove().run();
    var a = manager.getCompletePortals(first).getFirst();
    var c = manager.getCompletePortals(third).getFirst();
    assertTrue(PortalLinks.connect(a, c));
    var records = saved();
    assertEquals("forest", records.get(1).getAsJsonObject().get("linkedPortalWorld").getAsString());
    assertFalse(records.get(0).getAsJsonObject().has("linkedPortalWorld"));
    regions.clear();
    var nether = world("nether");
    announce(nether);
    regions.remove().run();
    var b = manager.getCompletePortals(nether).getFirst();
    assertNull(b.getLinkedPortal());
    assertSame(a, c.getLinkedPortal());
    assertSame(c, a.getLinkedPortal());
  }

  @Test
  void removingTheFirstEntranceDoesNotRelinkAReplacementAtTheSameCoordinates() throws IOException {
    var sky = world("sky");
    var destination = row("nether", "sky");
    destination.addProperty("customMetadata", "not part of the link");
    start(row("sky", "nether"), destination);
    regions.remove().run();
    var old = manager.getCompletePortals().getFirst();
    var geometry = old.getPortalGeometry();
    assertTrue(manager.removePortal(old, CustomPortalDestroyCause.PLUGIN, null));
    var replacement = new CompletePortal(type, sky, geometry);
    assertSame(
        replacement,
        manager.createNew(replacement, null, CustomPortalIgniteCause.LOAD_PORTAL, null));
    var data = saved();
    var deferred = data.get(0).getAsJsonObject();
    assertEquals("not part of the link", deferred.get("customMetadata").getAsString());
    assertTrue(deferred.keySet().stream().noneMatch(key -> key.startsWith("linkedPortal")));
    regions.clear();
    var nether = world("nether");
    announce(nether);
    regions.remove().run();
    assertNull(manager.getCompletePortals(nether).getFirst().getLinkedPortal());
    assertNull(replacement.getLinkedPortal());
  }

  @Test
  void retryAfterCancelledIgnitionDoesNotLoseTheRowOrCreateDuplicates() throws IOException {
    var sky = world("sky");
    var entry = row("sky", null);
    doAnswer(
            call -> {
              call.<CustomPortalIgniteEvent>getArgument(0).setCancelled(true);
              return null;
            })
        .doNothing()
        .when(events)
        .callEvent(any(CustomPortalIgniteEvent.class));
    start(entry);
    regions.remove().run();
    assertTrue(manager.getCompletePortals().isEmpty());
    assertEquals(entry, saved().get(0));
    announce(sky);
    announce(sky);
    assertEquals(1, regions.size());
    regions.remove().run();
    assertEquals(1, manager.getCompletePortals().size());
    assertEquals(1, saved().size());
  }

  @Test
  void disabledPluginDoesNotAccessRegionsFromOldTasks() throws IOException {
    var sky = world("sky");
    var entry = row("sky", null);
    start(entry);
    when(plugin.isEnabled()).thenReturn(false);
    regions.remove().run();
    announce(sky);
    verifyNoInteractions(template);
    assertTrue(regions.isEmpty());
    assertEquals(entry, saved().get(0));
  }
}
