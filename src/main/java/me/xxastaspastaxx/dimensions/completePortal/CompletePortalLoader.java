package me.xxastaspastaxx.dimensions.completePortal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Load all saved complete portals */
public class CompletePortalLoader {

  // Each row gets its own identity, even across successive loads of identical JSON.
  private static final class PendingPortal {
    final JsonElement data;
    final int number;
    SavedPortal saved;
    WeakReference<CompletePortal> restoredPeer;
    // A region task may be discarded when a world unloads. Don't pin the old world.
    WeakReference<World> scheduled;

    PendingPortal(JsonElement data, int number) {
      this.data = data;
      this.number = number;
    }

    boolean scheduledFor(World world) {
      return scheduled != null && scheduled.refersTo(world);
    }

    CompletePortal availablePeer() {
      var peer = restoredPeer == null ? null : restoredPeer.get();
      return peer != null && !peer.isBroken() && peer.getLinkedPortal() == null ? peer : null;
    }
  }

  private final LinkedHashSet<PendingPortal> pending = new LinkedHashSet<>();
  private final HashMap<SavedPortal.Position, PendingPortal> pendingLinks = new HashMap<>();
  private boolean snapshotReady;

  private final Path target;

  private final Gson gson = new GsonBuilder().serializeNulls().setPrettyPrinting().create();

  /** Constructor of the portal loader */
  public CompletePortalLoader() {
    this(Path.of("./plugins/Dimensions/data/savedPortals.json"));
  }

  CompletePortalLoader(Path target) {
    this.target = target;
    try {
      if (Files.notExists(target)) {
        Files.createDirectories(target.getParent());
        Files.createFile(target);
      }
      snapshotReady = Files.size(target) == 0;
    } catch (IOException e) {
      Dimensions.getInstance().getLogger().log(Level.SEVERE, "Cannot initialize " + target, e);
    }
  }

  synchronized void cancelPendingRestores() {
    cancelAutosave();
    snapshotReady = false;
    pending.clear();
    pendingLinks.clear();
  }

  /** Load all the portals from the .json file */
  public synchronized void loadAll() {
    cancelPendingRestores();
    CompletePortalManager owner = Dimensions.getCompletePortalManager();

    try (Reader reader = Files.newBufferedReader(target)) {
      if (Files.size(target) == 0) {
        snapshotReady = true;
        return;
      }
      JsonArray portals = gson.fromJson(reader, JsonArray.class);
      if (portals == null) throw new IOException("Expected a saved portal list");

      for (int i = 0; i < portals.size(); i++) {
        // Keep the original JSON until registration succeeds, including unknown or invalid rows.
        var entry = new PendingPortal(portals.get(i), i + 1);
        pending.add(entry);
        try {
          entry.saved = SavedPortal.read(entry.data.getAsJsonObject());
          if (entry.saved.peer() != null) pendingLinks.putIfAbsent(entry.saved.center(), entry);
        } catch (RuntimeException error) {
          logRestoreFailure(entry.number, error);
        }
      }
      for (var entry : List.copyOf(pending)) {
        if (entry.saved != null) trySchedule(owner, entry);
      }
      snapshotReady = true;
    } catch (Exception e) {
      snapshotReady = false;
      Dimensions.getInstance().getLogger().log(Level.SEVERE, "Cannot load " + target, e);
    }
  }

  synchronized void worldLoaded(CompletePortalManager owner, World world) {
    if (!snapshotReady || pending.isEmpty() || owner != Dimensions.getCompletePortalManager())
      return;
    String name = world.getName();
    if (Bukkit.getWorld(name) != world) return;
    for (var entry : List.copyOf(pending)) {
      if (entry.saved != null
          && name.equalsIgnoreCase(entry.saved.center().world())
          && !entry.scheduledFor(world)) {
        trySchedule(owner, entry);
      }
    }
  }

  /** Turn live entrances back into pending rows before releasing their world. */
  synchronized Map<CompletePortal, CompletePortal> worldUnloaded(
      CompletePortalManager owner, World world) {
    if (owner != Dimensions.getCompletePortalManager()) return Map.of();
    var waiting = new IdentityHashMap<CompletePortal, PendingPortal>();
    for (var entry : pending) {
      if (entry.scheduledFor(world)) entry.scheduled = null;
      CompletePortal peer = entry.availablePeer();
      if (peer != null) waiting.put(peer, entry);
    }
    // Capture every link before disconnecting either end of a same-world pair.
    var rows = new LinkedHashMap<CompletePortal, PendingPortal>();
    for (CompletePortal portal : owner.getCompletePortals()) {
      if (portal.getWorld() != world) continue;
      var other = waiting.get(portal);
      var row = SavedPortal.snapshot(portal, other == null ? null : other.saved.center(), gson);
      var entry = new PendingPortal(row, pending.size() + rows.size() + 1);
      entry.saved = SavedPortal.read(row);
      CompletePortal peer = portal.getLinkedPortal();
      if (peer != null && peer.getWorld() != world && peer.getLinkedPortal() == portal)
        entry.restoredPeer = new WeakReference<>(peer);
      rows.put(portal, entry);
    }
    var retired = new LinkedHashMap<CompletePortal, CompletePortal>();
    rows.forEach(
        (portal, entry) -> {
          if (!owner.detach(portal)) return;
          retired.put(portal, entry.availablePeer());
          // Both sides are pending again. Either world may return first.
          var other = waiting.get(portal);
          if (other != null) other.restoredPeer = null;
          pending.add(entry);
          if (entry.saved.peer() != null) pendingLinks.putIfAbsent(entry.saved.center(), entry);
        });
    return retired;
  }

  private void trySchedule(CompletePortalManager owner, PendingPortal entry) {
    try {
      var type = Dimensions.getCustomPortalManager().getCustomPortal(entry.saved.id());
      if (type == null || !type.isEnabled()) return;
      Location center = entry.saved.center().resolve();
      if (center == null) return;
      var tags = entry.saved.readTags(gson);
      World world = center.getWorld();
      entry.scheduled = new WeakReference<>(world);
      DimensionsScheduler.run(
          Dimensions.getInstance(),
          center,
          () -> {
            try {
              if (!current(owner, entry, world)) return;
              PortalGeometry geometry =
                  PortalGeometry.getPortalGeometry(type).getPortal(type, center);
              register(owner, entry, world, type, geometry, tags);
            } catch (RuntimeException error) {
              logRestoreFailure(entry.number, error);
            } finally {
              synchronized (this) {
                if (entry.scheduledFor(world)) entry.scheduled = null;
              }
            }
          });
    } catch (RuntimeException error) {
      entry.scheduled = null;
      logRestoreFailure(entry.number, error);
    }
  }

  private synchronized boolean current(
      CompletePortalManager owner, PendingPortal entry, World world) {
    return pending.contains(entry)
        && entry.scheduledFor(world)
        && owner == Dimensions.getCompletePortalManager()
        && Dimensions.getInstance().isEnabled()
        && Bukkit.getWorld(entry.saved.center().world()) == world;
  }

  // A save must see either the original row or the restored portal, never both.
  private synchronized void register(
      CompletePortalManager owner,
      PendingPortal entry,
      World world,
      CustomPortal type,
      PortalGeometry geometry,
      HashMap<String, Object> tags) {
    if (!current(owner, entry, world)) return;
    var saved = entry.saved;
    if (geometry != null) {
      // Resolve the other world at registration time. It may have changed since scheduling.
      Location peer = saved.peer() == null ? null : saved.peer().resolve();
      CompletePortal linked = peer == null ? null : owner.getCompletePortal(peer, false, false);
      if (linked != null && linked.getWorld() != peer.getWorld()) linked = null;
      // An entrance rebuilt at the same coordinates is a different portal.
      if (entry.restoredPeer != null && linked != entry.availablePeer()) linked = null;
      CompletePortal candidate = new CompletePortal(type, world, geometry);
      if (linked != null) candidate.setLinkedPortal(linked);
      candidate.setTags(tags);
      CompletePortal restored =
          owner.createNew(candidate, null, CustomPortalIgniteCause.LOAD_PORTAL, null);
      if (restored == null) return;
      if (linked != null) PortalLinks.finishRestore(restored, linked);
      // A save between the two restorations must preserve both directions. Only
      // retain a return address when the other saved row points back here.
      PendingPortal other = pendingLinks.get(saved.peer());
      if (other != null && saved.center().equals(other.saved.peer())) {
        other.restoredPeer = new WeakReference<>(restored);
      }
    }
    // The portal was registered or the loaded world no longer contains its frame.
    pending.remove(entry);
    pendingLinks.remove(saved.center(), entry);
  }

  private void logRestoreFailure(int number, RuntimeException error) {
    Dimensions.getInstance()
        .getLogger()
        .log(
            Level.WARNING, "Keeping unrestored portal at entry " + number + " in " + target, error);
  }

  /**
   * Save all portals inside the .json file
   *
   * @param portals
   */
  public void save(List<CompletePortal> portals) {
    save(portals, true);
  }

  public synchronized void save(List<CompletePortal> portals, boolean destroy) {

    if (!snapshotReady) {
      // A reload replaces the manager and its pending work as soon as this method returns.
      if (destroy) throw new IllegalStateException("Cannot reload before loading " + target);
      Dimensions.getInstance()
          .getLogger()
          .warning(
              "Skipping portal save because the existing snapshot has not loaded successfully.");
      return;
    }
    // Never retire live portals on a failed save.
    cancelAutosave();
    var current = copy(portals);
    write(snapshot(current), null);
    if (destroy) {
      for (CompletePortal portal : current) portal.destroy(null);
    }
  }

  // All three fields are protected by the loader monitor. Tasks from an earlier
  // load, synchronous save or reload cannot publish over the current snapshot.
  private Object requested;
  private Object writer;
  private JsonArray waiting;

  private void cancelAutosave() {
    requested = null;
    writer = null;
    waiting = null;
  }

  synchronized void requestSave(Dimensions plugin, List<CompletePortal> portals) {
    if (!snapshotReady || requested != null || !plugin.isEnabled()) return;
    Object token = new Object();
    requested = token;
    try {
      DimensionsScheduler.run(plugin, () -> capture(token, plugin, portals));
    } catch (RuntimeException failure) {
      if (requested == token) requested = null;
      plugin.getLogger().log(Level.WARNING, "Could not schedule portal autosave", failure);
    }
  }

  private synchronized void capture(Object token, Dimensions plugin, List<CompletePortal> portals) {
    if (requested != token) return;
    Logger logger = plugin.getLogger();
    try {
      if (!plugin.isEnabled()) return;
      // Only the global task reads portals, worlds and add-on tags. Even nested
      // tag values are detached before handing any work to the async scheduler.
      JsonArray current = snapshot(copy(portals));
      // Add-on code can call save or reload while the snapshot is being built.
      if (requested != token) return;
      waiting = current;
    } catch (RuntimeException failure) {
      logger.log(Level.SEVERE, "Could not capture portal state for " + target, failure);
      return;
    } finally {
      if (requested == token) requested = null;
    }
    if (writer != null) return;
    Object job = new Object();
    writer = job;
    try {
      DimensionsScheduler.runAsync(plugin, () -> writeWaiting(job, logger));
    } catch (RuntimeException failure) {
      writer = null;
      waiting = null;
      logger.log(Level.WARNING, "Could not schedule portal file write", failure);
    }
  }

  private void writeWaiting(Object job, Logger logger) {
    while (true) {
      JsonArray contents;
      synchronized (this) {
        if (job != writer) return;
        if (waiting == null) {
          writer = null;
          return;
        }
        contents = waiting;
        waiting = null;
      }
      try {
        write(contents, job);
      } catch (RuntimeException failure) {
        logger.log(Level.SEVERE, "Could not autosave portals to " + target, failure);
      }
    }
  }

  private static List<CompletePortal> copy(List<CompletePortal> portals) {
    synchronized (portals) {
      return new ArrayList<>(portals);
    }
  }

  private JsonArray snapshot(List<CompletePortal> portals) {
    JsonArray result = new JsonArray();
    var waitingPeers = new IdentityHashMap<CompletePortal, SavedPortal.Position>();
    for (var entry : pending) {
      if (entry.restoredPeer != null) {
        var peer = entry.availablePeer();
        if (peer == null) {
          result.add(SavedPortal.withoutLink(entry.data.getAsJsonObject()));
          continue;
        }
        waitingPeers.put(peer, entry.saved.center());
      }
      result.add(entry.data);
    }
    for (CompletePortal portal : portals) {
      result.add(SavedPortal.snapshot(portal, waitingPeers.get(portal), gson));
    }
    return result;
  }

  void stage(Path staged, JsonArray contents) throws IOException {
    try (BufferedWriter out = Files.newBufferedWriter(staged)) {
      gson.toJson(contents, out);
      out.newLine();
    }
  }

  private void write(JsonArray contents, Object job) {
    // Stage off-thread for autosaves. Only the final atomic move needs to
    // serialize with a reload, load or synchronous shutdown save.
    try {
      Path staged = Files.createTempFile(target.getParent(), "savedPortals-", ".tmp");
      try {
        stage(staged, contents);
        synchronized (this) {
          if (job == null || job == writer) {
            Files.move(
                staged,
                target,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
          }
        }
      } finally {
        Files.deleteIfExists(staged);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Could not save portals to " + target, e);
    }
  }
}
