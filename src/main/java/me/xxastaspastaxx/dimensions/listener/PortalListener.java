package me.xxastaspastaxx.dimensions.listener;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntitySolid;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.bukkit.Bukkit;
import org.bukkit.ExplosionResult;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.block.FluidLevelChangeEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

public class PortalListener implements Listener {

  private Runnable unregisterPacketListener;

  public PortalListener(Dimensions pl) {
    try {
      var events = PacketEvents.getAPI().getEventManager();
      var listener =
          events.registerListener(
              new PacketListenerAbstract(PacketListenerPriority.MONITOR) {
                @Override
                public void onPacketSend(PacketSendEvent event) {
                  if (event.getPacketType() == PacketType.Play.Server.CHUNK_DATA) {
                    WrapperPlayServerChunkData wrapper = new WrapperPlayServerChunkData(event);
                    Player player = event.getPlayer();
                    if (player != null) {
                      for (CompletePortal complete :
                          Dimensions.getCompletePortalManager()
                              .getCompletePortals(
                                  player.getWorld(),
                                  wrapper.getColumn().getX(),
                                  wrapper.getColumn().getZ())) {
                        complete.fill(player);
                      }
                    }
                  }
                }
              });
      unregisterPacketListener =
          () -> {
            try {
              events.unregisterListener(listener);
            } catch (RuntimeException | LinkageError error) {
              // PacketEvents may already be disabled. Let shutdown continue to the portal save.
              pl.getLogger()
                  .log(
                      java.util.logging.Level.WARNING,
                      "Could not unregister PacketEvents listener",
                      error);
            }
          };
    } catch (Throwable t) {
      pl.getLogger().warning("Failed to register PacketEvents listener: " + t.getMessage());
    }

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  /** Bukkit's HandlerList does not manage PacketEvents registrations. */
  public synchronized void cancelTasks() {
    Runnable unregister = unregisterPacketListener;
    unregisterPacketListener = null;
    if (unregister != null) unregister.run();
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void onPlayerWalk(PlayerMoveEvent e) {
    handlePositionChange(e.getPlayer(), e.getFrom(), e.getTo());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onPortalTeleport(PlayerTeleportEvent e) {
    handlePositionChange(e.getPlayer(), e.getFrom(), e.getTo());
  }

  private void handlePositionChange(Player p, Location from, Location to) {
    if (to == null) return;
    if (to.getWorld() == from.getWorld()
        && to.getBlockX() == from.getBlockX()
        && to.getBlockY() == from.getBlockY()
        && to.getBlockZ() == from.getBlockZ()) return;

    CompletePortal complTo =
        Dimensions.getCompletePortalManager().getCompletePortal(to, false, false);

    CompletePortal complFrom =
        Dimensions.getCompletePortalManager().getCompletePortal(from, false, false);

    if (DimensionsSettings.enableDebugLogging && (complTo != null || complFrom != null)) {
      Bukkit.getLogger()
          .info(
              "[Dimensions-Debug] handlePositionChange for player "
                  + p.getName()
                  + ": from="
                  + from.getBlockX()
                  + ","
                  + from.getBlockY()
                  + ","
                  + from.getBlockZ()
                  + " (complFrom="
                  + (complFrom != null ? complFrom.getCenter() : "null")
                  + "), to="
                  + to.getBlockX()
                  + ","
                  + to.getBlockY()
                  + ","
                  + to.getBlockZ()
                  + " (complTo="
                  + (complTo != null ? complTo.getCenter() : "null")
                  + ")");
    }

    if (DimensionsSettings.enableNetherPortalEffect && complTo != null) {
      p.sendBlockChange(
          to, DimensionsUtils.getNetherPortalEffect(complTo.getPortalGeometry().iszAxis()));
    }
    if (DimensionsSettings.enableNetherPortalEffect && complFrom != null) {
      var interior = complFrom.getPortalEntities();
      if (!interior.isEmpty() && interior.getFirst() instanceof PortalEntitySolid) {
        p.sendBlockChange(
            from,
            complFrom
                .getCustomPortal()
                .getInsideBlockData(complFrom.getPortalGeometry().iszAxis()));
      } else {
        p.sendBlockChange(from, from.getBlock().getBlockData());
      }
    }

    if (complFrom != null && complFrom.hasInHold(p)) {
      if (complTo != null && complFrom.equals(complTo)) {
        if (DimensionsSettings.enableDebugLogging) {
          Bukkit.getLogger()
              .info(
                  "[Dimensions-Debug] handlePositionChange player "
                      + p.getName()
                      + " moved within same portal; returning early");
        }
        return;
      }
      if (DimensionsSettings.enableDebugLogging) {
        Bukkit.getLogger()
            .info(
                "[Dimensions-Debug] Removing player "
                    + p.getName()
                    + " from hold of portal "
                    + complFrom.getCenter());
      }
      complFrom.removeFromHold(p);
    }

    if (complTo != null) {
      if (DimensionsSettings.enableDebugLogging) {
        Bukkit.getLogger()
            .info(
                "[Dimensions-Debug] Player "
                    + p.getName()
                    + " is inside portal "
                    + complTo.getCenter()
                    + "; calling handleEntity");
      }
      complTo.handleEntity(p);
    }
  }

  final ConcurrentMap<Player, Long> clicked = new ConcurrentHashMap<>();

  private boolean recentlyIgnited(Player player) {
    Long last = clicked.get(player);
    if (last == null) return false;
    if (System.currentTimeMillis() - last < 500) return true;
    clicked.remove(player, last);
    return false;
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onPortalInteract(PlayerInteractEvent e) {

    if (e.getAction() == Action.RIGHT_CLICK_BLOCK
        || e.getAction() == Action.RIGHT_CLICK_AIR
        || e.getAction() == Action.LEFT_CLICK_BLOCK) {
      try {
        int rad =
            (int)
                ((e.getAction() == Action.RIGHT_CLICK_BLOCK
                        || e.getAction() == Action.LEFT_CLICK_BLOCK)
                    ? Math.min(
                        Math.ceil(
                            e.getClickedBlock()
                                .getLocation()
                                .distance(e.getPlayer().getEyeLocation())),
                        5)
                    : 5);
        List<Block> los = e.getPlayer().getLineOfSight(null, rad);
        for (Block block : los) {
          if (Dimensions.getCompletePortalManager()
                  .getCompletePortal(block.getLocation(), false, false)
              != null) {
            e.setCancelled(true);
            break;
          }
        }
      } catch (IllegalStateException ex) {
      }
    }
    if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getItem() == null) return;
    Location target = e.getClickedBlock().getRelative(e.getBlockFace()).getLocation();
    if (Dimensions.getCompletePortalManager().getCompletePortal(target, false, false) != null)
      return;

    Player player = e.getPlayer();
    ItemStack item = e.getItem();
    for (CustomPortal type : Dimensions.getCustomPortalManager().getCustomPortals()) {
      if (type.tryIgnite(player, item, target) == null) continue;
      e.setCancelled(true);
      clicked.put(player, System.currentTimeMillis());
      if (player.getGameMode() != GameMode.CREATIVE && DimensionsSettings.consumeItems) {
        consumeLighter(e, item);
      }
      return;
    }
  }

  private void consumeLighter(PlayerInteractEvent event, ItemStack item) {
    if (item.getType().name().endsWith("_BUCKET")) {
      if (event.getHand() != null) {
        event.getPlayer().getInventory().setItem(event.getHand(), item.withType(Material.BUCKET));
      }
    } else if (item.getItemMeta() instanceof Damageable meta
        && (meta.hasMaxDamage() || item.getType().getMaxDurability() > 0)) {
      if (!meta.isUnbreakable() && event.getHand() != null) {
        event.getPlayer().damageItemStack(event.getHand(), 1);
      }
    } else {
      item.setAmount(item.getAmount() - 1);
    }
  }

  @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
  public void onPlayerClick(PlayerAnimationEvent e) {
    Player p = e.getPlayer();

    if (recentlyIgnited(p)) return;
    if (e.getAnimationType() == PlayerAnimationType.ARM_SWING) {
      if (DimensionsSettings.enableDebugLogging) {
        Bukkit.getLogger()
            .info("[Dimensions-Debug] onPlayerClick ARM_SWING detected for player " + p.getName());
      }
      try {
        List<Block> los = p.getLineOfSight(null, 5);
        if (DimensionsSettings.enableDebugLogging) {
          Bukkit.getLogger().info("[Dimensions-Debug] Line of sight block count: " + los.size());
        }
        for (Block block : los) {
          boolean isAir = DimensionsUtils.isAir(block);
          CompletePortal portal =
              Dimensions.getCompletePortalManager()
                  .getCompletePortal(block.getLocation(), false, false);
          if (DimensionsSettings.enableDebugLogging) {
            Bukkit.getLogger()
                .info(
                    "[Dimensions-Debug] LOS Block at "
                        + block.getX()
                        + ","
                        + block.getY()
                        + ","
                        + block.getZ()
                        + " is "
                        + block.getType()
                        + " (isAir="
                        + isAir
                        + "), portal="
                        + (portal != null ? portal.getCenter() : "null"));
          }
          if (!isAir) {
            if (DimensionsSettings.enableDebugLogging) {
              Bukkit.getLogger().info("[Dimensions-Debug] LOS Block is solid; breaking loop");
            }
            break;
          }
          if (portal != null) {
            if (DimensionsSettings.enableDebugLogging) {
              Bukkit.getLogger()
                  .info("[Dimensions-Debug] Found portal in LOS, attempting to destroy it");
            }
            Dimensions.getCompletePortalManager()
                .removePortal(portal, CustomPortalDestroyCause.PLAYER_INSIDE, p);
            break;
          }
        }
      } catch (Throwable ex) {
        if (DimensionsSettings.enableDebugLogging) {
          Bukkit.getLogger()
              .info(
                  "[Dimensions-Debug] Error in onPlayerClick LOS processing: "
                      + ex.getClass().getName()
                      + ": "
                      + ex.getMessage());
          ex.printStackTrace();
        }
      }
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  public void onBucketEmpty(PlayerBucketEmptyEvent e) {
    e.setCancelled(bucketEvent(e.getPlayer(), e.getBlockClicked().getRelative(e.getBlockFace())));
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  public void onBucketFill(PlayerBucketFillEvent e) {
    e.setCancelled(bucketEvent(e.getPlayer(), e.getBlockClicked().getRelative(e.getBlockFace())));
  }

  public boolean bucketEvent(Player p, Block eventBlock) {
    try {
      int rad = (int) Math.ceil(eventBlock.getLocation().distance(p.getEyeLocation()));
      List<Block> los = p.getLineOfSight(null, rad);
      for (Block block : los) {
        if (Dimensions.getCompletePortalManager()
                .getCompletePortal(block.getLocation(), false, false)
            != null) {
          return true;
        }
      }
    } catch (IllegalStateException ex) {
    }
    return false;
  }

  /**
   * @deprecated Priming does not tell us whether the explosion will damage a portal.
   */
  @Deprecated
  public void onExplode(ExplosionPrimeEvent e) {}

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onEntityExplode(EntityExplodeEvent event) {
    handleExplosion(
        event.getExplosionResult(),
        event.blockList(),
        event.getEntity(),
        CustomPortalDestroyCause.ENTITY);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onBlockExplode(BlockExplodeEvent event) {
    handleExplosion(
        event.getExplosionResult(),
        event.blockList(),
        null,
        CustomPortalDestroyCause.BLOCK_PHYSICS);
  }

  private void handleExplosion(
      ExplosionResult result, List<Block> blocks, Entity entity, CustomPortalDestroyCause cause) {
    if ((result != ExplosionResult.DESTROY && result != ExplosionResult.DESTROY_WITH_DECAY)
        || blocks.isEmpty()
        || !DimensionsSettings.listenToEvents.contains(cause.name())) return;

    var manager = Dimensions.getCompletePortalManager();
    var removed = new IdentityHashMap<CompletePortal, Boolean>();
    // Ask break listeners once per entrance. Keep protected blocks out of this blast,
    // while still allowing damage to unrelated terrain and other entrances.
    blocks.removeIf(
        block -> {
          for (var portal : manager.getCompletePortals(block.getLocation(), true, false)) {
            if (!removed.computeIfAbsent(portal, p -> manager.removePortal(p, cause, entity)))
              return true;
          }
          return false;
        });
  }

  @EventHandler(ignoreCancelled = true)
  public void onLiquidFlow(BlockFromToEvent e) {
    if (Dimensions.getCompletePortalManager()
                .getCompletePortal(e.getBlock().getLocation(), false, false)
            != null
        || Dimensions.getCompletePortalManager()
                .getCompletePortal(e.getToBlock().getLocation(), false, false)
            != null) {
      e.setCancelled(true);
    }
  }

  // BLOCK CHANGE EVENT VVVV

  @EventHandler(ignoreCancelled = true)
  public void onBlockFade(BlockFadeEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_PHYSICS));
  }

  @EventHandler(ignoreCancelled = true)
  public void onBlockGrow(BlockGrowEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_BEHAVIOUR));
  }

  @EventHandler(ignoreCancelled = true)
  public void onBlockBurn(BlockBurnEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_PHYSICS));
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onPistonExtend(BlockPistonExtendEvent e) {
    checkPiston(e, e.getBlocks());
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onPistonRetract(BlockPistonRetractEvent e) {
    checkPiston(e, e.getBlocks());
  }

  private void checkPiston(BlockPistonEvent event, List<Block> blocks) {
    var cause = CustomPortalDestroyCause.PISTON;
    if (!DimensionsSettings.listenToEvents.contains(cause.name())) return;
    var base = event.getBlock();
    var direction = event.getDirection();
    // The base stays in place. The head can enter a portal even when nothing is pushed.
    if (handleBlockChange(base, null, cause, false)
        || (event instanceof BlockPistonExtendEvent
            && handleBlockChange(base.getRelative(direction), null, cause))) {
      event.setCancelled(true);
      return;
    }
    for (Block block : blocks) {
      if (handleBlockChange(block, null, cause)
          || handleBlockChange(block.getRelative(direction), null, cause)) {
        event.setCancelled(true);
        return;
      }
    }
  }

  @EventHandler(ignoreCancelled = true)
  public void onRedstone(BlockRedstoneEvent e) {
    handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.REDSTONE);
  }

  @EventHandler(ignoreCancelled = true)
  public void onCauldronChange(CauldronLevelChangeEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_BEHAVIOUR));
  }

  @EventHandler(ignoreCancelled = true)
  public void onFluidChange(FluidLevelChangeEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.FLUID));
  }

  @EventHandler(ignoreCancelled = true)
  public void onFurnaceBurn(FurnaceBurnEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_BEHAVIOUR));
  }

  @EventHandler(ignoreCancelled = true)
  public void onLeavesDecay(LeavesDecayEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_PHYSICS));
  }

  @EventHandler(ignoreCancelled = true)
  public void onMoistureChange(MoistureChangeEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_PHYSICS));
  }

  @EventHandler(ignoreCancelled = true)
  public void onSpongeAbsorb(SpongeAbsorbEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_BEHAVIOUR));
  }

  @EventHandler(ignoreCancelled = true)
  public void onBlockPhysics(BlockPhysicsEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), null, CustomPortalDestroyCause.BLOCK_PHYSICS));
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onBlockBreak(BlockBreakEvent e) {
    e.setCancelled(handleBlockChange(e.getBlock(), e.getPlayer(), CustomPortalDestroyCause.PLAYER));
  }

  // BLOCK CHANGE EVENT ^^^^^

  public boolean handleBlockChange(Block block, Entity ent, CustomPortalDestroyCause cause) {

    // Break and piston events run before the frame block has been removed. A block that
    // still matches the frame here cannot be used as evidence that the portal will survive.
    return handleBlockChange(
        block,
        ent,
        cause,
        cause == CustomPortalDestroyCause.PLAYER || cause == CustomPortalDestroyCause.PISTON);
  }

  private boolean handleBlockChange(
      Block block, Entity ent, CustomPortalDestroyCause cause, boolean replacingBlock) {
    if (!DimensionsSettings.listenToEvents.contains(cause.name())) {
      if (DimensionsSettings.enableDebugLogging) {
        Bukkit.getLogger()
            .info(
                "[Dimensions-Debug] handleBlockChange ignore cause "
                    + cause.name()
                    + " for block at "
                    + block.getLocation());
      }
      return false;
    }

    List<CompletePortal> portals =
        Dimensions.getCompletePortalManager().getCompletePortals(block.getLocation(), true, false);
    if (DimensionsSettings.enableDebugLogging && !portals.isEmpty()) {
      Bukkit.getLogger()
          .info(
              "[Dimensions-Debug] handleBlockChange block at "
                  + block.getX()
                  + ","
                  + block.getY()
                  + ","
                  + block.getZ()
                  + " changed. Cause: "
                  + cause.name()
                  + ", Entity: "
                  + (ent != null ? ent.getName() : "null")
                  + ", Found portals count: "
                  + portals.size());
    }
    boolean cancel = false;
    for (CompletePortal portal : portals) {
      if (portal.isInsidePortal(block.getLocation(), false, false)) {
        if (cause == CustomPortalDestroyCause.BLOCK_PHYSICS) {
          continue;
        }
      } else if (!replacingBlock
          && portal.getPortalGeometry().isFrameBlock(portal.getCustomPortal(), block)) {
        continue;
      }

      if (DimensionsSettings.enableDebugLogging) {
        Bukkit.getLogger()
            .info(
                "[Dimensions-Debug] Removing portal "
                    + portal.getCenter()
                    + " due to block change");
      }
      cancel = !Dimensions.getCompletePortalManager().removePortal(portal, cause, ent) || cancel;
    }
    return cancel;
  }

  @EventHandler(ignoreCancelled = true)
  public void onDamage(EntityDamageEvent e) {
    DamageCause cause = e.getCause();
    if (!((e.getEntity() instanceof LivingEntity)
        && (cause.equals(DamageCause.SUFFOCATION)
            || cause.equals(DamageCause.LAVA)
            || cause.equals(DamageCause.DROWNING)
            || cause.equals(DamageCause.HOT_FLOOR)))) return;
    if (Dimensions.getCompletePortalManager()
            .getCompletePortal(e.getEntity().getLocation(), false, false)
        != null) e.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent e) {
    holdAtSpawn(e.getPlayer(), e.getPlayer().getLocation());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onRespawn(PlayerRespawnEvent e) {
    holdAtSpawn(e.getPlayer(), e.getRespawnLocation());
  }

  private void holdAtSpawn(Player player, Location location) {
    CompletePortal portal =
        Dimensions.getCompletePortalManager().getCompletePortal(location, false, false);
    if (portal != null) portal.pushToHold(player);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onDeath(PlayerDeathEvent e) {
    releasePlayer(e.getEntity());
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent e) {
    releasePlayer(e.getPlayer());
  }

  private void releasePlayer(Player player) {
    clicked.remove(player);
    // A teleport can have an origin countdown and an arrival reservation in another world.
    for (CompletePortal portal : Dimensions.getCompletePortalManager().getCompletePortals()) {
      portal.removeFromHold(player);
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onWorldLoad(WorldLoadEvent event) {
    var manager = Dimensions.getCompletePortalManager();
    if (manager != null) manager.worldLoaded(event.getWorld());
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onWorldUnload(WorldUnloadEvent event) {
    var manager = Dimensions.getCompletePortalManager();
    if (manager != null) manager.worldUnloading(event.getWorld());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onSave(WorldSaveEvent event) {
    var manager = Dimensions.getCompletePortalManager();
    if (manager != null) manager.requestSave();
  }
}
