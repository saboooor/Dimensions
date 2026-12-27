package me.xxastaspastaxx.dimensions.completePortal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Load all saved complete portals */
public class CompletePortalLoader {

  // Each scheduled restore gets its own identity, even across successive loads of the same row.
  private final LinkedHashMap<Object, JsonElement> pending = new LinkedHashMap<>();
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
    pending.clear();
  }

  /** Load all the portals from the .json file */
  public synchronized void loadAll() {
    pending.clear();
    snapshotReady = false;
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
        Object token = new Object();
        JsonElement row = portals.get(i);
        pending.put(token, row);
        try {
          scheduleRestore(owner, token, row.getAsJsonObject(), i + 1);
        } catch (RuntimeException error) {
          logRestoreFailure(i + 1, error);
        }
      }
      snapshotReady = true;
    } catch (Exception e) {
      snapshotReady = false;
      Dimensions.getInstance().getLogger().log(Level.SEVERE, "Cannot load " + target, e);
    }
  }

  private void scheduleRestore(
      CompletePortalManager owner, Object token, JsonObject row, int number) {
    CustomPortal type =
        Dimensions.getCustomPortalManager().getCustomPortal(text(row, "customPortal"));
    if (type == null || !type.isEnabled()) return;
    Location center = location(row, "world", "center");
    if (center == null) return;
    Location peer =
        row.has("linkedPortalWorld")
            ? location(row, "linkedPortalWorld", "linkedPortalCenter")
            : null;
    HashMap<String, Object> tags =
        row.has("portalTags") && !row.get("portalTags").isJsonNull()
            ? gson.fromJson(
                text(row, "portalTags"), new TypeToken<HashMap<String, Object>>() {}.getType())
            : null;
    DimensionsScheduler.run(
        Dimensions.getInstance(),
        center,
        () -> {
          try {
            if (owner != Dimensions.getCompletePortalManager()) return;
            PortalGeometry geometry =
                PortalGeometry.getPortalGeometry(type).getPortal(type, center);
            // A save must see either the original row or the restored portal, never both.
            synchronized (this) {
              if (!pending.containsKey(token) || owner != Dimensions.getCompletePortalManager())
                return;
              if (geometry == null) {
                // This world is loaded and the frame is gone.
                pending.remove(token);
                return;
              }
              // The other end may have registered while this region was loading.
              CompletePortal linked =
                  peer == null ? null : owner.getCompletePortal(peer, false, false);
              CompletePortal candidate = new CompletePortal(type, center.getWorld(), geometry);
              if (linked != null) candidate.setLinkedPortal(linked);
              candidate.setTags(tags);
              CompletePortal restored =
                  owner.createNew(candidate, null, CustomPortalIgniteCause.LOAD_PORTAL, null);
              if (restored == null) return;
              if (linked != null && restored.getLinkedPortal() == linked)
                linked.setLinkedPortal(restored);
              pending.remove(token);
            }
          } catch (RuntimeException error) {
            logRestoreFailure(number, error);
          }
        });
  }

  private void logRestoreFailure(int number, RuntimeException error) {
    Dimensions.getInstance()
        .getLogger()
        .log(
            Level.WARNING, "Keeping unrestored portal at entry " + number + " in " + target, error);
  }

  private static String text(JsonObject row, String key) {
    JsonElement value = row.get(key);
    if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
      throw new IllegalArgumentException("Expected text for " + key);
    return value.getAsString();
  }

  private static Location location(JsonObject row, String worldKey, String prefix) {
    World world = Bukkit.getWorld(text(row, worldKey));
    if (world == null) return null;
    Location location =
        new Location(
            world,
            coordinate(row, prefix + "X"),
            coordinate(row, prefix + "Y"),
            coordinate(row, prefix + "Z"));
    location.checkFinite();
    return location;
  }

  private static double coordinate(JsonObject row, String key) {
    JsonElement value = row.get(key);
    if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
      throw new IllegalArgumentException("Expected a number for " + key);
    return value.getAsDouble();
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
    JsonArray res = new JsonArray();
    pending.values().forEach(res::add);

    List<CompletePortal> portalsCopy;
    synchronized (portals) {
      portalsCopy = new ArrayList<>(portals);
    }

    for (CompletePortal portal : portalsCopy) {
      HashMap<String, Object> map = new HashMap<String, Object>();
      map.put("customPortal", portal.getCustomPortal().getPortalId());
      map.put("world", portal.getWorld().getName());
      map.put("centerX", portal.getCenter().getX());
      map.put("centerY", portal.getCenter().getY());
      map.put("centerZ", portal.getCenter().getZ());

      CompletePortal linked = portal.getLinkedPortal();
      if (linked != null) {
        map.put("linkedPortalWorld", linked.getWorld().getName());
        map.put("linkedPortalCenterX", linked.getCenter().getX());
        map.put("linkedPortalCenterY", linked.getCenter().getY());
        map.put("linkedPortalCenterZ", linked.getCenter().getZ());
      }

      map.put("portalTags", gson.toJson(portal.getTags()));
      res.add(gson.toJsonTree(map));
    }

    // Never truncate the last good snapshot or tear down live portals on a failed save.
    try {
      Path pending = Files.createTempFile(target.getParent(), "savedPortals-", ".tmp");
      try {
        try (BufferedWriter writer = Files.newBufferedWriter(pending)) {
          gson.toJson(res, writer);
          writer.newLine();
        }
        Files.move(
            pending, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } finally {
        Files.deleteIfExists(pending);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Could not save portals to " + target, e);
    }

    if (destroy) {
      for (CompletePortal portal : portalsCopy) portal.destroy(null);
    }
  }
}
