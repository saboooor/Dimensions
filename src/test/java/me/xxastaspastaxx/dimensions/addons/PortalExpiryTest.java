package me.xxastaspastaxx.dimensions.addons;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.Map;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class PortalExpiryTest {
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final Runnable explode = mock(Runnable.class);

  @Test
  void aDestructivePrefixIsNotAnInstructionToRemoveBlocks() {
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      PortalExpiry.expire(portal, null, "DestroyNothing", explode);
      PortalExpiry.expire(portal, null, "Destroy{explode%100}oops", explode);
      verifyNoInteractions(manager, portal, explode);
    }
  }

  @Test
  void cancelledBreakNeverRemovesBlocksOrTriggersAnExplosion() {
    var user = mock(Entity.class);
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      PortalExpiry.expire(portal, user, "Destroy{explode%100}", explode);
      PortalExpiry.expire(portal, null, "Close{explode%100}", explode);
      verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, user);
      verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);
      verifyNoInteractions(portal, explode);
    }
  }

  @Test
  void reloadDuringBreakCannotRunTheOldDestructiveAction() {
    try (var dimensions = mockStatic(Dimensions.class)) {
      var replacement = mock(CompletePortalManager.class);
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager, replacement);
      when(manager.removePortal(portal, CustomPortalDestroyCause.PLUGIN, null)).thenReturn(true);
      PortalExpiry.expire(portal, null, "Destroy{explode%100}", explode);
      verifyNoInteractions(portal, replacement, explode);
    }
  }

  @Test
  void closeKeepsTheFrameAndRunsTheRequestedEffectAfterRemoval() {
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      when(manager.removePortal(portal, CustomPortalDestroyCause.PLUGIN, null)).thenReturn(true);
      PortalExpiry.expire(portal, null, "Close{explode%100}", explode);
      verifyNoInteractions(portal);
      var order = inOrder(manager, explode);
      order.verify(manager).removePortal(portal, CustomPortalDestroyCause.PLUGIN, null);
      order.verify(explode).run();
    }
  }

  @Test
  void destroyRemovesOnlyFrameBlocksOnAllThreePlanes() {
    var geometry = mock(PortalGeometry.class);
    var type = mock(CustomPortal.class);
    var world = mock(World.class);
    when(portal.getWorld()).thenReturn(world);
    when(portal.getPortalGeometry()).thenReturn(geometry);
    when(portal.getCustomPortal()).thenReturn(type);
    when(geometry.isFrameBlock(eq(type), any())).thenCallRealMethod();
    when(geometry.getMin()).thenReturn(new Vector(0, 0, 0));
    Map<Vector, Block> blocks = new HashMap<>();
    when(world.getBlockAt(anyInt(), anyInt(), anyInt()))
        .thenAnswer(
            i -> {
              var position =
                  new Vector(
                      (int) i.getArgument(0), (int) i.getArgument(1), (int) i.getArgument(2));
              return blocks.computeIfAbsent(
                  position,
                  key -> {
                    var block = mock(Block.class);
                    when(block.getLocation()).thenReturn(key.toLocation(world));
                    if (key.getX() % 3 != 0 || key.getY() % 3 != 0 || key.getZ() % 3 != 0)
                      when(type.isPortalBlock(block)).thenReturn(true);
                    return block;
                  });
            });
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      when(manager.removePortal(portal, CustomPortalDestroyCause.PLUGIN, null)).thenReturn(true);
      for (Vector max :
          new Vector[] {new Vector(0, 3, 3), new Vector(3, 0, 3), new Vector(3, 3, 0)}) {
        blocks.clear();
        when(geometry.getMax()).thenReturn(max);
        var corner = world.getBlockAt(0, 0, 0);
        when(type.isPortalBlock(corner)).thenReturn(true);
        PortalExpiry.expire(portal, null, "Destroy", explode);
        assertEquals(12, blocks.size());
        verify(corner).setType(Material.AIR);
        for (var entry : blocks.entrySet()) {
          var p = entry.getKey();
          if (p.equals(new Vector())) continue;
          if (p.getX() % 3 == 0 && p.getY() % 3 == 0 && p.getZ() % 3 == 0)
            verifyNoInteractions(entry.getValue());
          else verify(entry.getValue()).setType(Material.AIR);
        }
      }
      verifyNoInteractions(explode);
    }
  }

  @Test
  void destroySparesSharedEdgesReplacementBlocksAndBlocksWithStoredData() {
    var world = mock(World.class);
    var type = mock(CustomPortal.class);
    var geometry = PortalGeometry.nullGeometry().createGeometry(new Vector(), new Vector(3, 4, 0));
    when(portal.getPortalGeometry()).thenReturn(geometry);
    when(portal.getCustomPortal()).thenReturn(type);
    when(portal.getWorld()).thenReturn(world);
    var frame = mock(Block.class);
    var shared = mock(Block.class);
    var edited = mock(Block.class);
    var container = mock(Block.class);
    when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(frame);
    when(world.getBlockAt(3, 1, 0)).thenReturn(shared);
    when(world.getBlockAt(3, 2, 0)).thenReturn(edited);
    when(world.getBlockAt(3, 3, 0)).thenReturn(container);
    var point = new Location(world, 3, 1, 0);
    when(shared.getLocation()).thenReturn(point);
    when(frame.getLocation()).thenReturn(new Location(world, 0, 0, 0));
    when(manager.getCompletePortal(point, true, true)).thenReturn(mock(CompletePortal.class));
    when(type.isPortalBlock(frame)).thenReturn(true);
    when(type.isPortalBlock(shared)).thenReturn(true);
    when(type.isPortalBlock(container)).thenReturn(true);
    when(container.getState(false)).thenReturn(mock(TileState.class));
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      when(manager.removePortal(portal, CustomPortalDestroyCause.PLUGIN, null)).thenReturn(true);
      PortalExpiry.expire(portal, null, "Destroy", explode);
      verify(frame, atLeastOnce()).setType(Material.AIR);
      verify(shared, never()).setType(any());
      verify(edited, never()).setType(any());
      verify(container, never()).setType(any());
    }
  }

  @Test
  void percentageUsesAllOneHundredRollsAndIgnoresMalformedChances() {
    for (int roll = 0; roll < 100; roll++) {
      assertEquals(roll < 25, PortalExpiry.shouldExplode("Destroy{explode%25}", roll));
      assertFalse(PortalExpiry.shouldExplode("Close{explode%0}", roll));
      assertTrue(PortalExpiry.shouldExplode("Close{explode%100}", roll));
    }
    assertFalse(PortalExpiry.shouldExplode("Destroy{explode%101}", 0));
    assertFalse(PortalExpiry.shouldExplode("Close{explode%oops}", 0));
  }
}
