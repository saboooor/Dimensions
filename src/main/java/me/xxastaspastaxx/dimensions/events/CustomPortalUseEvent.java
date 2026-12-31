package me.xxastaspastaxx.dimensions.events;

import java.util.List;
import java.util.function.Consumer;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired when an entity uses a portal, before travel.
 *
 * @author astas
 */
public class CustomPortalUseEvent extends Event implements Cancellable {

  private static final HandlerList HANDLERS = new HandlerList();

  private boolean cancelled = false;
  private boolean teleportDisabled;

  private CompletePortal completePortal;
  private Entity entity;

  private CompletePortal destinationPortal;
  private Location destinationOverride;
  private Boolean linkDestination;
  private final List<Consumer<Boolean>> results;

  /**
   * The constructor of the event
   *
   * @param completePortal the portal being used
   * @param entity the entity using the portal
   * @param destinationPortal the destination of the portal
   */
  public CustomPortalUseEvent(
      CompletePortal completePortal, Entity entity, CompletePortal destinationPortal) {
    this(completePortal, entity, destinationPortal, null);
  }

  /** The dispatcher supplies a list to notify after the attempt ends. */
  public CustomPortalUseEvent(
      CompletePortal completePortal,
      Entity entity,
      CompletePortal destinationPortal,
      List<Consumer<Boolean>> results) {
    this.results = results;
    this.completePortal = completePortal;
    this.entity = entity;
    this.destinationPortal = destinationPortal;
  }

  /**
   * Register for travel that succeeded and still has a live source when this listener runs. A
   * failed, cancelled or superseded attempt must release reservations. External dispatchers using
   * the original constructor have no asynchronous result and retain the immediate event behavior.
   */
  public void onTeleportResult(Consumer<Boolean> listener) {
    if (results == null) listener.accept(!isCancelled());
    else results.add(success -> listener.accept(success && !completePortal.isBroken()));
  }

  /**
   * Report a completed trip even if an earlier handler consumed the entrance on its last use.
   * Uncancelled uses handed off via disableTeleport (commands or proxy transfers) also count. This
   * acknowledges the handoff, not the outcome on the remote server. As with onTeleportResult,
   * register during dispatch. The callback runs on the source region while it is available, or on
   * the global scheduler after the world unloads. External events without managed travel notify
   * immediately.
   */
  public void onUseResult(Consumer<Boolean> listener) {
    if (results == null) listener.accept(!isCancelled());
    else
      results.add(success -> listener.accept(success || (isTeleportDisabled() && !isCancelled())));
  }

  /** Suppress movement for this use while still letting other listeners handle the event. */
  public void disableTeleport() {
    teleportDisabled = true;
  }

  public boolean isTeleportDisabled() {
    return teleportDisabled;
  }

  /** Whether the dispatcher handles travel after event dispatch and reports its outcome. */
  public boolean isManagedTeleport() {
    return results != null;
  }

  /** Get the portal being used */
  public CompletePortal getCompletePortal() {
    return completePortal;
  }

  /** Get the entity using the portal */
  public Entity getEntity() {
    return entity;
  }

  /**
   * Override the destination portal
   *
   * @param destinationPortal the new portal to teleport to
   */
  public void setDestinationPortal(CompletePortal destinationPortal) {
    this.destinationPortal = destinationPortal;
    destinationOverride = null;
    linkDestination = null;
  }

  /** Override automatic pairing for a portal selected by a listener, including the preview. */
  public void setDestinationPortal(CompletePortal destinationPortal, boolean linkDestination) {
    setDestinationPortal(destinationPortal);
    this.linkDestination = linkDestination;
  }

  /**
   * Choose a point in destination-world coordinates for this attempt only. Core travel loads the
   * region and checks the site after dispatch. A later portal selection supersedes this point.
   */
  public void setDestinationLocation(Location target, boolean linkDestination) {
    target.checkFinite();
    if (target.getWorld() == null)
      throw new IllegalArgumentException("Destination requires a world");
    destinationOverride = target.clone();
    destinationPortal = null;
    this.linkDestination = linkDestination;
  }

  /** A copy of the point selected for this attempt, or null for ordinary portal travel. */
  public Location getDestinationOverride() {
    return destinationOverride == null ? null : destinationOverride.clone();
  }

  /** Whether an exit found at the selected point should become a persistent link. */
  public boolean shouldLinkDestination() {
    return Boolean.TRUE.equals(linkDestination);
  }

  /** Use the default pairing rules unless a listener requested a specific link policy. */
  public boolean shouldLinkDestination(CompletePortal preview) {
    return linkDestination != null ? linkDestination : destinationPortal == preview;
  }

  /** Get the destination portal */
  public CompletePortal getDestinationPortal() {
    return destinationPortal;
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }

  @Override
  public boolean isCancelled() {
    return cancelled;
  }

  @Override
  public void setCancelled(boolean arg0) {
    this.cancelled = arg0;
  }
}
