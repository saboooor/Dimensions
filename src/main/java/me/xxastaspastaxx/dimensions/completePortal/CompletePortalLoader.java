package me.xxastaspastaxx.dimensions.completePortal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Load all saved complete portals */
public class CompletePortalLoader {

  private static final String FILE_PATH = "./plugins/Dimensions/data/savedPortals.json";

  private Gson gson;
  private final List<HashMap<String, Object>> inactivePortals = new ArrayList<>();

  /** Constructor of the portal loader */
  public CompletePortalLoader() {
    gson = new GsonBuilder().setPrettyPrinting().create();

    File f = new File(FILE_PATH);
    if (!f.exists()) {
      try {
        f.getParentFile().mkdirs();
        f.createNewFile();
      } catch (IOException e) {
        e.printStackTrace();
      }
    }
  }

  /** Load all the portals from the .json file */
  public void loadAll() {
    inactivePortals.clear();
    File f = new File(FILE_PATH);
    if (!f.exists() || f.length() == 0) return;

    try (Reader reader = Files.newBufferedReader(f.toPath())) {
      ArrayList<HashMap<String, Object>> portals =
          gson.fromJson(reader, new TypeToken<ArrayList<HashMap<String, Object>>>() {}.getType());
      if (portals == null) return;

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
        if (world == null) continue;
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
                PortalGeometry geom =
                    PortalGeometry.getPortalGeometry(customPortal).getPortal(customPortal, loc);
                if (geom == null) return;

                CompletePortal linked = null;

                if (portal.containsKey("linkedPortalWorld")) {
                  World linkedWorld = Bukkit.getWorld((String) portal.get("linkedPortalWorld"));
                  if (linkedWorld != null) {
                    Location linkedLoc =
                        new Location(
                            linkedWorld,
                            (double) portal.get("linkedPortalCenterX"),
                            (double) portal.get("linkedPortalCenterY"),
                            (double) portal.get("linkedPortalCenterZ"));
                    linked =
                        Dimensions.getCompletePortalManager()
                            .getCompletePortal(linkedLoc, false, false);
                  }
                }

                CompletePortal completePortal =
                    new CompletePortal(customPortal, world, geom, linked);
                completePortal.setTags(
                    gson.fromJson(
                        (String) portal.get("portalTags"),
                        new TypeToken<HashMap<String, Object>>() {}.getType()));

                Dimensions.getCompletePortalManager()
                    .createNew(completePortal, null, CustomPortalIgniteCause.LOAD_PORTAL, null);
              } catch (Exception e) {
                e.printStackTrace();
              }
            });
      }
    } catch (Exception e) {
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

    ArrayList<HashMap<String, Object>> res = new ArrayList<HashMap<String, Object>>();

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
    Path target = Path.of(FILE_PATH);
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
