package me.xxastaspastaxx.dimensions.listener;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Bukkit;
import org.bukkit.ExplosionResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalListenerTest {
  private final Player player = mock(Player.class);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final World world = mock(World.class);
  private final Location location = new Location(world, 2, 65, 1);
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private PortalListener listener;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    var plugin = mock(Dimensions.class);
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
    listener = new PortalListener(plugin);
  }

  @AfterEach
  void tearDown() {
    dimensions.close();
    bukkit.close();
  }

  @Test
  void quitReleasesTheOriginAndAnyPendingDestination() {
    var exit = mock(CompletePortal.class);
    when(manager.getCompletePortals()).thenReturn(new ArrayList<>(List.of(portal, exit)));
    listener.clicked.put(player, System.currentTimeMillis());
    var event = mock(PlayerQuitEvent.class);
    when(event.getPlayer()).thenReturn(player);
    listener.onQuit(event);
    verify(portal).removeFromHold(player);
    verify(exit).removeFromHold(player);
    assertTrue(listener.clicked.isEmpty());
  }

  @Test
  void deathCancelsTravelAndRespawnHoldsOnlyTheNewPortal() {
    var exit = mock(CompletePortal.class);
    when(manager.getCompletePortals()).thenReturn(new ArrayList<>(List.of(portal)));
    var death = mock(PlayerDeathEvent.class);
    when(death.getEntity()).thenReturn(player);
    listener.onDeath(death);
    verify(portal).removeFromHold(player);
    var respawn = mock(PlayerRespawnEvent.class);
    when(respawn.getPlayer()).thenReturn(player);
    when(respawn.getRespawnLocation()).thenReturn(location);
    when(manager.getCompletePortal(location, false, false)).thenReturn(exit);
    listener.onRespawn(respawn);
    verify(exit).pushToHold(player);
    verify(portal, never()).pushToHold(player);
  }

  @Test
  void cancelledMovementDoesNotStartOrReleaseTravel() throws ReflectiveOperationException {
    var walk = PortalListener.class.getMethod("onPlayerWalk", PlayerMoveEvent.class);
    var teleport = PortalListener.class.getMethod("onPortalTeleport", PlayerTeleportEvent.class);
    for (var method : List.of(walk, teleport)) {
      var handler = method.getAnnotation(EventHandler.class);
      assertTrue(handler.ignoreCancelled());
      assertEquals(EventPriority.MONITOR, handler.priority());
    }
  }

  private Block protectedFrame() {
    var frame = mock(Block.class);
    var type = mock(CustomPortal.class);
    when(frame.getLocation()).thenReturn(location);
    when(manager.getCompletePortals(location, true, false)).thenReturn(List.of(portal));
    when(portal.getCustomPortal()).thenReturn(type);
    when(portal.getPortalGeometry()).thenReturn(PortalGeometry.nullGeometry());
    when(type.isPortalBlock(frame)).thenReturn(true);
    return frame;
  }

  @SuppressWarnings("deprecation")
  @Test
  void primingAnExplosionCannotRemoveAnIntactPortal() throws ReflectiveOperationException {
    var event = mock(ExplosionPrimeEvent.class);
    when(event.getEntity()).thenReturn(player);
    when(player.getLocation()).thenReturn(location);
    when(manager.getNearestPortals(eq(location), anyInt()))
        .thenReturn(new ArrayList<>(List.of(portal)));
    listener.onExplode(event);
    verify(manager, never()).removePortal(any(), any(), any());
    assertNull(
        PortalListener.class
            .getMethod("onExplode", ExplosionPrimeEvent.class)
            .getAnnotation(EventHandler.class));
  }

  @Test
  void explosionHandlersSkipCancelledEventsAndRespectPriorBlockFilters()
      throws ReflectiveOperationException {
    for (var method :
        List.of(
            PortalListener.class.getMethod("onEntityExplode", EntityExplodeEvent.class),
            PortalListener.class.getMethod("onBlockExplode", BlockExplodeEvent.class))) {
      var handler = method.getAnnotation(EventHandler.class);
      assertTrue(handler.ignoreCancelled());
      assertEquals(EventPriority.HIGHEST, handler.priority());
    }
    var blast = mock(EntityExplodeEvent.class);
    when(blast.getExplosionResult()).thenReturn(ExplosionResult.DESTROY);
    when(blast.blockList()).thenReturn(List.of());
    listener.onEntityExplode(blast);
    verify(manager, never()).removePortal(any(), any(), any());
  }

  @Test
  void explosionsRespectProtectionOnEveryHitWithoutCancellingOtherDamage() {
    var first = protectedFrame();
    var second = mock(Block.class);
    var next = location.clone().add(0, 1, 0);
    when(second.getLocation()).thenReturn(next);
    when(manager.getCompletePortals(next, true, false)).thenReturn(List.of(portal));
    var soil = mock(Block.class);
    when(soil.getLocation()).thenReturn(location.clone().add(6, 0, 0));
    var blocks = new ArrayList<>(List.of(first, soil, second));
    var blast = mock(EntityExplodeEvent.class);
    when(blast.getEntity()).thenReturn(player);
    when(blast.getExplosionResult()).thenReturn(ExplosionResult.DESTROY_WITH_DECAY);
    when(blast.blockList()).thenReturn(blocks);
    listener.onEntityExplode(blast);
    verify(manager).removePortal(portal, CustomPortalDestroyCause.ENTITY, player);
    verify(blast, never()).setCancelled(anyBoolean());
    assertEquals(List.of(soil), blocks);
  }

  @Test
  void aBlockExplosionCanHitTheEdgeOfALargeFrameFarFromItsCenter() {
    var frame = protectedFrame();
    var blocks = new ArrayList<>(List.of(frame));
    var blast = mock(BlockExplodeEvent.class);
    when(blast.getExplosionResult()).thenReturn(ExplosionResult.DESTROY);
    when(blast.blockList()).thenReturn(blocks);
    when(manager.removePortal(portal, CustomPortalDestroyCause.BLOCK_PHYSICS, null))
        .thenReturn(true);
    listener.onBlockExplode(blast);
    verify(manager).removePortal(portal, CustomPortalDestroyCause.BLOCK_PHYSICS, null);
    verify(manager, never()).getNearestPortals(any(), anyInt());
    assertEquals(List.of(frame), blocks);
  }

  @Test
  void harmlessExplosionsLeavePortalsInPlaceEvenWhenTheyTriggerFrameBlocks() {
    var blast = mock(BlockExplodeEvent.class);
    var frame = protectedFrame();
    when(blast.blockList()).thenReturn(List.of(frame));
    for (var result : List.of(ExplosionResult.KEEP, ExplosionResult.TRIGGER_BLOCK)) {
      when(blast.getExplosionResult()).thenReturn(result);
      listener.onBlockExplode(blast);
    }
    verify(manager, never()).removePortal(any(), any(), any());
  }

  @Test
  void playerBreakingAnIntactFrameCanBeStoppedEvenJustAfterIgnition() {
    var frame = protectedFrame();
    listener.clicked.put(player, System.currentTimeMillis());
    var event = mock(BlockBreakEvent.class);
    when(event.getBlock()).thenReturn(frame);
    when(event.getPlayer()).thenReturn(player);
    listener.onBlockBreak(event);
    verify(manager).removePortal(portal, CustomPortalDestroyCause.PLAYER, player);
    verify(event).setCancelled(true);
  }

  @Test
  void ordinaryPhysicsDoesNotBreakAnIntactFrame() {
    assertFalse(
        listener.handleBlockChange(protectedFrame(), null, CustomPortalDestroyCause.BLOCK_PHYSICS));
    verify(manager, never()).removePortal(any(), any(), any());
  }

  @Test
  void ordinaryPhysicsHonorsTheFrameProvidersMaterialCheck() {
    var block = protectedFrame();
    var type = portal.getCustomPortal();
    when(type.isPortalBlock(block)).thenReturn(false);
    var geometry = mock(PortalGeometry.class);
    when(portal.getPortalGeometry()).thenReturn(geometry);
    when(geometry.isFrameBlock(type, block)).thenReturn(true);
    assertFalse(listener.handleBlockChange(block, null, CustomPortalDestroyCause.BLOCK_PHYSICS));
    verify(manager, never()).removePortal(any(), any(), any());
  }

  @Test
  void aStickyPistonCannotPullAProtectedFrameBlock() {
    var frame = protectedFrame();
    var base = mock(Block.class);
    var event = mock(BlockPistonRetractEvent.class);
    when(event.getBlock()).thenReturn(base);
    when(event.getDirection()).thenReturn(BlockFace.WEST);
    when(event.getBlocks()).thenReturn(List.of(frame));
    listener.onPistonRetract(event);
    verify(manager).removePortal(portal, CustomPortalDestroyCause.PISTON, null);
    verify(event).setCancelled(true);
  }

  @Test
  void anExtendingPistonHeadCannotEnterAProtectedInteriorEvenWithNoPushedBlocks() {
    var target = protectedFrame();
    when(portal.isInsidePortal(location, false, false)).thenReturn(true);
    var base = mock(Block.class);
    when(base.getRelative(BlockFace.EAST)).thenReturn(target);
    var event = mock(BlockPistonExtendEvent.class);
    when(event.getBlock()).thenReturn(base);
    when(event.getDirection()).thenReturn(BlockFace.EAST);
    listener.onPistonExtend(event);
    verify(manager).removePortal(portal, CustomPortalDestroyCause.PISTON, null);
    verify(event).setCancelled(true);
  }

  private PlayerInteractEvent igniteWith(ItemStack item, CustomPortal... types) {
    var event = mock(PlayerInteractEvent.class);
    var frame = mock(Block.class);
    var inside = mock(Block.class);
    var definitions = mock(CustomPortalManager.class);
    dimensions.when(Dimensions::getCustomPortalManager).thenReturn(definitions);
    when(definitions.getCustomPortals()).thenReturn(new ArrayList<>(List.of(types)));
    when(event.getPlayer()).thenReturn(player);
    when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
    when(event.getClickedBlock()).thenReturn(frame);
    when(event.getBlockFace()).thenReturn(BlockFace.UP);
    when(event.getItem()).thenReturn(item);
    when(event.getHand()).thenReturn(EquipmentSlot.OFF_HAND);
    when(frame.getRelative(BlockFace.UP)).thenReturn(inside);
    when(frame.getLocation()).thenReturn(location);
    when(player.getEyeLocation()).thenReturn(location.clone().add(0, 1, 0));
    when(inside.getLocation()).thenReturn(location);
    listener.onPortalInteract(event);
    return event;
  }

  @Test
  void onlyTheFirstSuccessfulDefinitionConsumesAnIgnitionItem() {
    var lighter = mock(ItemStack.class);
    when(lighter.getType()).thenReturn(Material.FIRE_CHARGE);
    when(lighter.getAmount()).thenReturn(4);
    var rejected = mock(CustomPortal.class);
    var matching = mock(CustomPortal.class);
    var duplicate = mock(CustomPortal.class);
    when(matching.tryIgnite(player, lighter, location)).thenReturn(portal);
    when(duplicate.tryIgnite(player, lighter, location)).thenReturn(portal);
    var event = igniteWith(lighter, rejected, matching, duplicate);
    verify(rejected).tryIgnite(player, lighter, location);
    verify(event).setCancelled(true);
    verify(lighter).setAmount(3);
    verifyNoInteractions(duplicate);
  }

  @Test
  void unbreakableLightersDoNotLoseDurability() {
    var lighter = mock(ItemStack.class);
    var meta = mock(Damageable.class);
    when(lighter.getType()).thenReturn(Material.FLINT_AND_STEEL);
    when(lighter.getItemMeta()).thenReturn(meta);
    when(meta.isUnbreakable()).thenReturn(true);
    var matching = mock(CustomPortal.class);
    when(matching.tryIgnite(player, lighter, location)).thenReturn(portal);
    verify(igniteWith(lighter, matching)).setCancelled(true);
    verify(meta, never()).setDamage(anyInt());
    verify(player, never()).damageItemStack(any(EquipmentSlot.class), anyInt());
    verify(lighter, never()).setAmount(anyInt());
  }

  @Test
  void damageableLighterUsesTheCorrectHandAndServerDurabilityRules() {
    var lighter = mock(ItemStack.class);
    when(lighter.getType()).thenReturn(Material.FLINT_AND_STEEL);
    when(lighter.getItemMeta()).thenReturn(mock(Damageable.class));
    var matching = mock(CustomPortal.class);
    when(matching.tryIgnite(player, lighter, location)).thenReturn(portal);
    igniteWith(lighter, matching);
    verify(player).damageItemStack(EquipmentSlot.OFF_HAND, 1);
    verify(lighter, never()).setAmount(anyInt());
  }
}
