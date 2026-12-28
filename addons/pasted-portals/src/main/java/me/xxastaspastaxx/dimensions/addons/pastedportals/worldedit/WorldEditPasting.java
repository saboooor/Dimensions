package me.xxastaspastaxx.dimensions.addons.pastedportals.worldedit;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extent.AbstractDelegateExtent;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.eventbus.EventBus;
import com.sk89q.worldedit.util.eventbus.Subscribe;
import com.sk89q.worldedit.world.block.BlockStateHolder;
import org.bukkit.Bukkit;

public class WorldEditPasting implements AutoCloseable {
  private final EventBus bus;
  private volatile boolean active = true;

  public WorldEditPasting() {
    this(WorldEdit.getInstance().getEventBus());
  }

  WorldEditPasting(EventBus bus) {
    this.bus = bus;
    bus.register(this);
  }

  @Override
  public void close() {
    if (!active) return;
    active = false;
    bus.unregister(this);
  }

  @Subscribe(priority = com.sk89q.worldedit.util.eventbus.EventHandler.Priority.VERY_EARLY)
  public void onEditSessionEvent(EditSessionEvent event) {
    install(event, true);
  }

  @Subscribe(priority = com.sk89q.worldedit.util.eventbus.EventHandler.Priority.VERY_LATE)
  public void onEditSessionEventLate(EditSessionEvent event) {
    install(event, false);
  }

  private void install(EditSessionEvent event, boolean early) {
    // WorldEdit fires this event for multiple stages of the same edit.
    if (!active || event.getStage() != EditSession.Stage.BEFORE_CHANGE || event.getWorld() == null)
      return;
    Actor actor = event.getActor();
    if (actor == null || !actor.isPlayer()) return;
    var world = Bukkit.getWorld(event.getWorld().getName());
    if (world != null)
      event.setExtent(new WorldEditLogger(actor, event.getExtent(), early, world, () -> active));
  }
}

abstract class AbstractLoggingExtent extends AbstractDelegateExtent {

  protected AbstractLoggingExtent(Extent extent) {
    super(extent);
  }

  protected <T extends BlockStateHolder<T>> void onBlockChange(BlockVector3 position, T block) {}

  @Override
  public <T extends BlockStateHolder<T>> boolean setBlock(BlockVector3 location, T block)
      throws WorldEditException {
    boolean changed = super.setBlock(location, block);
    if (changed) onBlockChange(location, block);
    return changed;
  }
}
