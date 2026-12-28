package me.xxastaspastaxx.dimensions.addons.pastedportals.worldedit;

import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BlockStateHolder;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.pastedportals.PastedPortalSign;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public class WorldEditLogger extends AbstractLoggingExtent {
  private final UUID actor;
  private final World world;
  private final BooleanSupplier active;
  private final boolean early;
  private final Set<CompletePortal> pending = ConcurrentHashMap.newKeySet();

  public WorldEditLogger(Actor actor, Extent extent, boolean early) {
    this(actor, extent, early, actorWorld(actor), () -> true);
  }

  private static World actorWorld(Actor actor) {
    Player player = Bukkit.getPlayer(actor.getUniqueId());
    return player == null ? null : player.getWorld();
  }

  WorldEditLogger(Actor actor, Extent extent, boolean early, World world, BooleanSupplier active) {
    super(extent);
    this.actor = actor.getUniqueId();
    this.early = early;
    this.world = world;
    this.active = active;
  }

  @Override
  protected <T extends BlockStateHolder<T>> void onBlockChange(BlockVector3 position, T block) {
    if (world == null || !active.getAsBoolean()) return;
    if (!early && !"minecraft:oak_wall_sign".equals(block.getBlockType().getId())) return;

    Location point =
        new Location(world, position.getBlockX(), position.getBlockY(), position.getBlockZ());
    if (!early) {
      DimensionsScheduler.runDelayed(
          Dimensions.getInstance(),
          point,
          () -> {
            if (!active.getAsBoolean()
                || !world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) return;
            var player = Bukkit.getPlayer(actor);
            if (player != null) PastedPortalSign.ignite(point.getBlock(), player);
          },
          20);
      return;
    }

    // Query the edited position itself, including a shared frame. No world reads on the edit
    // thread.
    var manager = Dimensions.getCompletePortalManager();
    if (manager == null) return;
    for (CompletePortal portal : manager.getCompletePortals(point, true, false)) {
      if (!pending.add(portal)) continue;
      var center = portal.getCenter();
      Runnable remove =
          () -> {
            try {
              if (active.getAsBoolean() && manager == Dimensions.getCompletePortalManager())
                manager.removePortal(
                    portal, CustomPortalDestroyCause.PLUGIN, Bukkit.getPlayer(actor));
            } finally {
              pending.remove(portal);
            }
          };
      if (Bukkit.isOwnedByCurrentRegion(center)) remove.run();
      else DimensionsScheduler.run(Dimensions.getInstance(), center, remove);
    }
  }
}
