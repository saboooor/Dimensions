package me.xxastaspastaxx.dimensions.completePortal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.bukkit.Location;
import org.bukkit.World;

/** Narrows frequent block and chunk queries. The portal geometry remains the final authority. */
final class PortalChunkIndex {
  private record Key(World world, int x, int z) {}

  private final CopyOnWriteArrayList<CompletePortal> all;
  private final Map<Key, List<CompletePortal>> chunks = new ConcurrentHashMap<>();
  private final Map<CompletePortal, List<Key>> coverage = new ConcurrentHashMap<>();
  private volatile boolean scanAll;

  PortalChunkIndex(CopyOnWriteArrayList<CompletePortal> all) {
    this.all = all;
  }

  boolean contains(CompletePortal portal) {
    return portal != null && (scanAll ? all.contains(portal) : coverage.containsKey(portal));
  }

  List<CompletePortal> at(Location point) {
    if (all.isEmpty() || scanAll) return all;
    return inChunk(point.getWorld(), point.getBlockX() >> 4, point.getBlockZ() >> 4);
  }

  List<CompletePortal> inChunk(World world, int x, int z) {
    if (scanAll) return all;
    return chunks.getOrDefault(new Key(world, x, z), List.of());
  }

  // Serialize writers so overlapping frames retain the global registration order. Region reads
  // use copy-on-write snapshots, falling back to the master list during changes or for custom
  // shapes with unavailable or unreasonably large bounds.
  synchronized boolean add(CompletePortal portal) {
    var keys = keys(portal);
    scanAll = true;
    try {
      if (portal.brokenPortal || !all.addIfAbsent(portal)) return false;
      if (keys.isEmpty()) return true;
      for (Key key : keys)
        chunks.computeIfAbsent(key, ignored -> new CopyOnWriteArrayList<>()).add(portal);
      coverage.put(portal, keys);
      return true;
    } finally {
      scanAll = coverage.size() != all.size();
    }
  }

  synchronized boolean remove(CompletePortal portal) {
    scanAll = true;
    try {
      if (!all.remove(portal)) return false;
      var keys = coverage.remove(portal);
      if (keys != null) {
        for (Key key : keys) {
          var bucket = chunks.get(key);
          bucket.remove(portal);
          if (bucket.isEmpty()) chunks.remove(key);
        }
      }
      return true;
    } finally {
      scanAll = coverage.size() != all.size();
    }
  }

  private static List<Key> keys(CompletePortal portal) {
    var world = portal.getWorld();
    var geometry = portal.getPortalGeometry();
    var min = geometry.getMin();
    var max = geometry.getMax();
    if (world == null || min == null || max == null) return List.of();
    int x0 = min.getBlockX() >> 4, x1 = max.getBlockX() >> 4;
    int z0 = min.getBlockZ() >> 4, z1 = max.getBlockZ() >> 4;
    if (x1 < x0 || z1 < z0 || (x1 - x0 + 1L) * (z1 - z0 + 1L) > 256) return List.of();
    var keys = new ArrayList<Key>();
    for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) keys.add(new Key(world, x, z));
    return keys;
  }
}
