package me.xxastaspastaxx.dimensions.completePortal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Load all saved complete portals */
public class CompletePortalLoader {

  // Each scheduled restore gets its own identity, even across successive loads of the same row.
  private final LinkedHashMap<Object, HashMap<String, Object>> pending = new LinkedHashMap<>();
  private boolean snapshotReady;

  private final Path target;

  private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
  private final List<HashMap<String, Object>> inactivePortals = new ArrayList<>();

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
    inactivePortals.clear();
    pending.clear();
    snapshotReady = false;
    CompletePortalManager owner = Dimensions.getCompletePortalManager();

    try (Reader reader = Files.newBufferedReader(target)) {
      if (Files.size(target) == 0) {
        snapshotReady = true;
        return;
      }
      ArrayList<HashMap<String, Object>> portals =
          gson.fromJson(reader, new TypeToken<ArrayList<HashMap<String, Object>>>() {}.getType());
      if (portals == null) throw new IOException("Expected a saved portal list");

      for (HashMap<String, Object> portal : portals) {
        CustomPortal customPortal =
            Dimensions.getCustomPortalManager()
                .getCustomPortal((String) portal.get("customPortal"));
        // Keep saved locations, links and tags intact until their definition is enabled again.
        if (customPortal == null || !customPortal.isEnabled()) {
          inactivePortals.add(portal);
          continue;
        }
        World world = Bukkit.getWorld((String) portal.get("world"));
        Object token = new Object();
        pending.put(token, portal);
        if (world == null || customPortal == null) continue;
        Location loc =
            new Location(
                world,
                (double) portal.get("centerX"),
                (double) portal.get("centerY"),
                (double) portal.get("centerZ"));

        me.xxastaspastaxx.dimensions.DimensionsScheduler.run(
            Dimensions.getInstance(),
            loc,
            () -> {
              try {
                if (owner != Dimensions.getCompletePortalManager()) return;
                PortalGeometry geom =
                    PortalGeometry.getPortalGeometry(customPortal).getPortal(customPortal, loc);
                if (geom == null) {
                  // This world is loaded and the frame is gone.
                  synchronized (this) {
                    pending.remove(token);
                  }
                  return;
                }

                Location linkedLoc = null;

                if (portal.containsKey("linkedPortalWorld")) {
                  World linkedWorld = Bukkit.getWorld((String) portal.get("linkedPortalWorld"));
                  if (linkedWorld != null) {
                    linkedLoc =
                        new Location(
                            linkedWorld,
                            (double) portal.get("linkedPortalCenterX"),
                            (double) portal.get("linkedPortalCenterY"),
                            (double) portal.get("linkedPortalCenterZ"));
                  }
                }

                HashMap<String, Object> tags =
                    gson.fromJson(
                        (String) portal.get("portalTags"),
                        new TypeToken<HashMap<String, Object>>() {}.getType());
                // A save must see either the original row or the restored portal, never both.
                synchronized (this) {
                  if (!pending.containsKey(token) || owner != Dimensions.getCompletePortalManager())
                    return;
                  // A simultaneous restore may have just registered the other end of this link.
                  CompletePortal linked =
                      linkedLoc == null ? null : owner.getCompletePortal(linkedLoc, false, false);
                  CompletePortal candidate = new CompletePortal(customPortal, world, geom);
                  if (linked != null) candidate.setLinkedPortal(linked);
                  candidate.setTags(tags);
                  CompletePortal restored =
                      owner.createNew(candidate, null, CustomPortalIgniteCause.LOAD_PORTAL, null);
                  // A cancelled ignition must leave the saved row and any live peer untouched.
                  if (restored == null) return;
                  if (linked != null && restored.getLinkedPortal() == linked)
                    linked.setLinkedPortal(restored);
                  pending.remove(token);
                }
              } catch (Exception e) {
                e.printStackTrace();
              }
            });
      }
      snapshotReady = true;
    } catch (Exception e) {
      snapshotReady = false;
      Dimensions.getInstance().getLogger().log(Level.SEVERE, "Cannot load " + target, e);
    }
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
    ArrayList<HashMap<String, Object>> res = new ArrayList<>(pending.values());

    List<CompletePortal> portalsCopy;
    synchronized (portals) {
      portalsCopy = new ArrayList<>(portals);
    }
    res.addAll(inactivePortals);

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
      res.add(map);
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
