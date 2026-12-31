package me.xxastaspastaxx.dimensions.completePortal;

import static me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause.LOAD_PORTAL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import me.xxastaspastaxx.dimensions.listener.PortalListener;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

class PortalAutosaveTest {
  @TempDir Path directory;
  private final Dimensions plugin = mock(Dimensions.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final World world = mock(World.class);
  private final Logger logger = mock(Logger.class);
  private final HashMap<String, Object> tags = new HashMap<>();
  private final Queue<Runnable> global = new ArrayDeque<>(), disk = new ArrayDeque<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduler;
  private CompletePortalLoader loader;
  private CompletePortalManager manager;
  private PortalListener listener;
  private Path file;

  @BeforeEach
  void setup() throws Exception {
    file = directory.resolve("savedPortals.json");
    loader = new CompletePortalLoader(file);
    when(plugin.getLogger()).thenReturn(logger);
    when(plugin.isEnabled()).thenReturn(true);
    manager = new CompletePortalManager(plugin, loader);
    bukkit = mockStatic(Bukkit.class);
    var events = mock(PluginManager.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(events);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    var definitions = mock(CustomPortalManager.class);
    dimensions.when(Dimensions::getCustomPortalManager).thenReturn(definitions);
    scheduler = mockStatic(DimensionsScheduler.class);
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Runnable.class)))
        .thenAnswer(
            call -> {
              global.add(call.getArgument(1));
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.runAsync(eq(plugin), any(Runnable.class)))
        .thenAnswer(
            call -> {
              disk.add(call.getArgument(1));
              return mock(ScheduledTask.class);
            });
    listener = new PortalListener(plugin);
    when(type.isEnabled()).thenReturn(true);
    when(type.getPortalId()).thenReturn("gate");
    when(world.getName()).thenReturn("survival");
    when(portal.getCustomPortal()).thenReturn(type);
    when(portal.getPortalGeometry()).thenReturn(mock(PortalGeometry.class));
    when(portal.getWorld()).thenReturn(world);
    when(portal.getCenter()).thenReturn(new Location(world, -1.5, 65, 9));
    when(portal.getTags()).thenAnswer(call -> new HashMap<>(tags));
    assertSame(portal, manager.createNew(portal, null, LOAD_PORTAL, null));
  }

  @AfterEach
  void close() {
    scheduler.close();
    dimensions.close();
    bukkit.close();
  }

  private void event() {
    listener.onSave(new WorldSaveEvent(world));
  }

  private void capture(int uses) {
    tags.put("uses", uses);
    event();
    assertEquals(1, global.size());
    global.remove().run();
  }

  private JsonArray rows() throws IOException {
    return JsonParser.parseString(Files.readString(file)).getAsJsonArray();
  }

  private int savedUses() throws IOException {
    var tags = rows().get(0).getAsJsonObject().get("portalTags").getAsString();
    return JsonParser.parseString(tags).getAsJsonObject().get("uses").getAsInt();
  }

  @Test
  void worldSavesInOneTickCaptureOneDetachedSnapshot() throws Exception {
    var shared = new ArrayList<>(List.of(3, 5));
    tags.put("schedule", shared);
    for (int i = 0; i < 18; i++) event();
    assertEquals(1, global.size());
    assertTrue(disk.isEmpty());
    global.remove().run();
    assertEquals(1, disk.size());
    assertEquals(0, Files.size(file));
    shared.add(7);
    clearInvocations(world, portal, type);
    disk.remove().run();
    verifyNoInteractions(world, portal, type);

    assertEquals(1, rows().size());
    var row = rows().get(0).getAsJsonObject();
    assertEquals(-1.5, row.get("centerX").getAsDouble());
    assertEquals("survival", row.get("world").getAsString());
    assertEquals("gate", row.get("customPortal").getAsString());
    assertEquals(
        "[3,5]",
        JsonParser.parseString(row.get("portalTags").getAsString())
            .getAsJsonObject()
            .get("schedule")
            .toString());
  }

  @Test
  void aSlowDiskKeepsOnlyTheNewestWaitingSnapshot() throws Exception {
    for (int uses = 20; uses > 0; uses--) capture(uses);
    assertEquals(1, disk.size());
    disk.remove().run();
    assertEquals(1, savedUses());
    assertTrue(disk.isEmpty());
    capture(42);
    disk.remove().run();
    assertEquals(42, savedUses());
  }

  @Test
  void finalSaveSupersedesPendingCaptureAndDiskWork() throws Exception {
    capture(5);
    event();
    assertEquals(1, global.size());
    tags.put("uses", 6);
    manager.save(false);
    assertEquals(6, savedUses());
    global.remove().run();
    disk.remove().run();
    assertTrue(disk.isEmpty());
    assertEquals(6, savedUses());
    verify(portal, never()).destroy(null);
  }

  @Test
  void anOldWriterCannotOverwriteTheReplacementAfterReload() throws Exception {
    capture(2);
    tags.put("uses", 3);
    manager.save(true);
    verify(portal).destroy(null);
    assertEquals(3, savedUses());
    Files.writeString(file, "[{\"newManager\":true}]");
    disk.remove().run();
    assertEquals("[{\"newManager\":true}]", Files.readString(file));
  }

  @Test
  void pendingRowsSurviveAutosaveAndAReadFailureProtectsTheOldFile() throws Exception {
    String data = "[null,{\"customPortal\":\"unavailable\",\"metadata\":[1,2]}]";
    Files.writeString(file, data);
    loader.loadAll();
    capture(9);
    disk.remove().run();
    var stored = rows();
    assertEquals(3, stored.size());
    assertEquals(JsonParser.parseString(data).getAsJsonArray().get(1), stored.get(1));

    Files.writeString(file, "[invalid");
    loader.loadAll();
    event();
    while (!global.isEmpty()) global.remove().run();
    while (!disk.isEmpty()) disk.remove().run();
    assertEquals("[invalid", Files.readString(file));
  }

  @Test
  void failedReplacementLeavesNoTemporaryFileAndTheNextEventRetries() throws Exception {
    capture(1);
    Files.delete(file);
    Files.createDirectory(file);
    assertDoesNotThrow(disk.remove()::run);
    verify(logger, atLeastOnce()).log(eq(Level.SEVERE), anyString(), any(Throwable.class));
    try (var entries = Files.list(directory)) {
      assertEquals(List.of(file), entries.toList());
    }
    Files.delete(file);
    capture(8);
    disk.remove().run();
    assertEquals(8, savedUses());
  }

  @Test
  void aNonFinitePortalOrPeerCannotDisplaceTheLastReadableSnapshot() throws Exception {
    tags.put("uses", 7);
    manager.save(false);
    var original = Files.readString(file);
    var bad = new Location(world, Double.NaN, 64, 0);
    var peer = mock(CompletePortal.class);
    when(peer.getWorld()).thenReturn(world);
    when(peer.getCenter()).thenReturn(bad);
    when(portal.getLinkedPortal()).thenReturn(peer);
    capture(3);
    while (!disk.isEmpty()) disk.remove().run();
    assertEquals(original, Files.readString(file));
    when(portal.getLinkedPortal()).thenReturn(null);
    when(portal.getCenter()).thenReturn(bad);
    assertThrows(IllegalArgumentException.class, () -> manager.save(true));
    assertEquals(original, Files.readString(file));
    verify(portal, never()).destroy(null);

    when(portal.getCenter()).thenReturn(new Location(world, 0, 63, 42));
    capture(2);
    disk.remove().run();
    assertEquals(2, savedUses());
  }

  @Test
  void aRejectedTaskDoesNotBlockLaterAutosaves() throws Exception {
    scheduler
        .when(() -> DimensionsScheduler.run(eq(plugin), any(Runnable.class)))
        .thenThrow(new IllegalStateException("offline"))
        .thenAnswer(
            call -> {
              global.add(call.getArgument(1));
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.runAsync(eq(plugin), any(Runnable.class)))
        .thenThrow(new IllegalStateException("offline"))
        .thenAnswer(
            call -> {
              disk.add(call.getArgument(1));
              return mock(ScheduledTask.class);
            });

    event();
    assertTrue(global.isEmpty());
    capture(3);
    assertTrue(disk.isEmpty());
    capture(8);
    disk.remove().run();
    assertEquals(8, savedUses());
    verify(logger, times(2)).log(eq(Level.WARNING), anyString(), any(Throwable.class));
  }

  @Test
  void disabledPluginAndRetiredLoaderIgnoreLateWorldSaves() throws Exception {
    event();
    when(plugin.isEnabled()).thenReturn(false);
    global.remove().run();
    event();
    assertTrue(global.isEmpty());
    assertTrue(disk.isEmpty());
    when(plugin.isEnabled()).thenReturn(true);
    manager.save(true);
    event();
    assertTrue(global.isEmpty());
    assertTrue(disk.isEmpty());
  }

  @Test
  void aSynchronousSaveDuringTagSerializationWins() throws Exception {
    var once = new AtomicBoolean();
    doAnswer(
            call -> {
              var old = new HashMap<>(tags);
              if (once.compareAndSet(false, true)) {
                tags.put("uses", 77);
                manager.save(false);
              }
              return old;
            })
        .when(portal)
        .getTags();
    capture(6);
    assertEquals(77, savedUses());
    while (!disk.isEmpty()) disk.remove().run();
    assertEquals(77, savedUses());
  }

  private void duringStagedWrite(Runnable update) throws Exception {
    var staged = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    loader =
        new CompletePortalLoader(file) {
          @Override
          void stage(Path temp, JsonArray contents) throws IOException {
            super.stage(temp, contents);
            if (staged.getCount() == 0) return;
            staged.countDown();
            try {
              assertTrue(release.await(10, TimeUnit.SECONDS));
            } catch (InterruptedException interrupted) {
              Thread.currentThread().interrupt();
              throw new AssertionError(interrupted);
            }
          }
        };
    manager = new CompletePortalManager(plugin, loader);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    assertSame(portal, manager.createNew(portal, null, LOAD_PORTAL, null));
    capture(1);
    try (var worker = Executors.newSingleThreadExecutor()) {
      var task = worker.submit(disk.remove());
      try {
        assertTrue(staged.await(5, TimeUnit.SECONDS));
        update.run();
      } finally {
        release.countDown();
      }
      task.get(5, TimeUnit.SECONDS);
    }
    try (var entries = Files.list(directory)) {
      assertEquals(List.of(file), entries.toList());
    }
    assertTrue(disk.isEmpty());
  }

  @Test
  void reloadDoesNotWaitForStagingOrPublishAnOldSnapshotAfterIt() throws Exception {
    duringStagedWrite(
        () -> {
          capture(2);
          tags.put("uses", 3);
          manager.save(true);
        });
    assertEquals(3, savedUses());
    verify(portal).destroy(null);
  }

  @Test
  void aRunningWriterDrainsNewSnapshotsWithoutSpawningAnotherTask() throws Exception {
    duringStagedWrite(
        () -> {
          for (int i = 2; i <= 10; i++) capture(i);
          assertTrue(disk.isEmpty());
        });
    assertEquals(10, savedUses());
  }
}
