package me.xxastaspastaxx.dimensions.completePortal;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

/** A generated exit owns its temporary changes only until ignition succeeds. */
final class ExitPlacement implements AutoCloseable {
  private static final class Change {
    final Block block;
    final BlockData before;
    String placed;

    Change(Block block) {
      this.block = block;
      before = block.getBlockData();
    }
  }

  final Location base;
  final Location interior;
  private final List<Change> changes = new ArrayList<>();

  private ExitPlacement(Location base, Vector span) {
    this.base = base.clone();
    interior =
        base.toBlockLocation()
            .add(
                span.getBlockX() == 0 ? 0 : 1,
                span.getBlockY() == 0 ? 0 : 1,
                span.getBlockZ() == 0 ? 0 : 1);
  }

  static ExitPlacement capture(Location base, Vector span, List<Block> footprint) {
    var placement = new ExitPlacement(base, span);
    var manager = Dimensions.getCompletePortalManager();
    for (Block block : footprint) {
      if (protectedBlock(block, manager)) return null;
      placement.changes.add(new Change(block));
    }
    return placement;
  }

  private static boolean protectedBlock(Block block, CompletePortalManager manager) {
    // BlockData cannot restore tile contents, and the frame overlap test excludes side supports.
    return block.getState(false) instanceof TileState
        || manager.getCompletePortal(block.getLocation(), true, true) != null;
  }

  void recordPlacement() {
    // Detection and ignition may call add-ons that change these blocks again.
    for (Change change : changes) change.placed = change.block.getBlockData().getAsString();
  }

  void commit() {
    changes.clear();
  }

  @Override
  public void close() {
    if (changes.isEmpty()) return;
    var manager = Dimensions.getCompletePortalManager();
    // A listener may already have registered an entrance that relies on the platform.
    if (manager.getCompletePortal(interior, false, false) != null) return;
    RuntimeException failure = null;
    for (Change change : changes) {
      try {
        Block block = change.block;
        String current = block.getBlockData().getAsString();
        // A partial build can throw before we record its result.
        if (current.equals(change.before.getAsString())
            || (change.placed != null && !current.equals(change.placed))
            || protectedBlock(block, manager)) continue;
        block.setBlockData(change.before, false);
      } catch (RuntimeException error) {
        if (failure == null) failure = error;
        else if (failure != error) failure.addSuppressed(error);
      }
    }
    if (failure != null) throw failure;
  }
}
