package me.xxastaspastaxx.dimensions.completePortal;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** One synchronous removal pass. Do not retain players or client versions across redraws. */
final class PortalRemoval {
  private World world;
  private List<Player> all;
  private List<Player> sprites;
  private List<Player> fallback;

  void destroy(PortalEntity entity) {
    // Subclasses supplied by add-ons can override destroy or destroyBroadcast.
    var type = entity.getClass();
    if (type == PortalEntitySolid.class) ((PortalEntitySolid) entity).removeForViewers(this);
    else if (type == PortalEntitySand.class) ((PortalEntitySand) entity).removeForViewers(this);
    else if (type == PortalEntityText.class) ((PortalEntityText) entity).removeForViewers(this);
    else entity.destroyBroadcast();
  }

  private void viewers(Location location, boolean split) {
    World current = location.getWorld();
    if (current != world) {
      world = current;
      all = List.copyOf(world.getPlayers());
      sprites = null;
      fallback = null;
    }
    if (!split || sprites != null) return;
    sprites = new ArrayList<>();
    fallback = new ArrayList<>();
    for (Player viewer : all) {
      (DimensionsUtils.playerSupportsSprites(viewer) ? sprites : fallback).add(viewer);
    }
  }

  void blocks(Location location, boolean isFallback, Consumer<Player> despawn) {
    viewers(location, isFallback);
    remove(location, isFallback ? fallback : all, despawn);
  }

  void sprites(Location location, Consumer<Player> despawn) {
    viewers(location, true);
    remove(location, sprites, despawn);
  }

  private static void remove(Location location, List<Player> viewers, Consumer<Player> despawn) {
    if (viewers.isEmpty()) return;
    var block = location.getBlock().getBlockData();
    for (Player viewer : viewers) {
      if (despawn != null) despawn.accept(viewer);
      viewer.sendBlockChange(location, block);
    }
  }
}
