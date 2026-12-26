package me.xxastaspastaxx.dimensions.completePortal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonIOException;
import com.google.gson.reflect.TypeToken;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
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

  private static final String FILE_PATH = "./plugins/Dimensions/data/savedPortals.json";

  private Gson gson;

  /** Constructor of the portal loader */
  public CompletePortalLoader() {
    gson = new GsonBuilder().setPrettyPrinting().create();

    File f = new File(FILE_PATH);
    snapshotReady = f.length() == 0;
    if (!f.exists()) {
      try {
        f.getParentFile().mkdirs();
        f.createNewFile();
      } catch (IOException e) {
        e.printStackTrace();
      }
    }
  }

  synchronized void cancelPendingRestores() {
    pending.clear();
  }

  /** Load all the portals from the .json file */
  public void loadAll() {
    File f = new File(FILE_PATH);
    pending.clear();
    snapshotReady = f.length() == 0;
    if (snapshotReady) return;
    CompletePortalManager owner = Dimensions.getCompletePortalManager();

    try (Reader reader = new BufferedReader(new FileReader(f))) {
      ArrayList<HashMap<String, Object>> portals =
          gson.fromJson(reader, new TypeToken<ArrayList<HashMap<String, Object>>>() {}.getType());
      if (portals == null) return;

      for (HashMap<String, Object> portal : portals) {
        CustomPortal customPortal =
            Dimensions.getCustomPortalManager()
                .getCustomPortal((String) portal.get("customPortal"));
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
      e.printStackTrace();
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

      if (destroy) {
        portal.destroy(null);
      }
      res.add(map);
    }

    try (PrintWriter writer = new PrintWriter(FILE_PATH, "UTF-8")) {
      writer.println(gson.toJson(res));
    } catch (JsonIOException | IOException e) {
      e.printStackTrace();
    }
  }
}
