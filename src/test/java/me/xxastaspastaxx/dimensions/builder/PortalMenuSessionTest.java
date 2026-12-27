package me.xxastaspastaxx.dimensions.builder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PortalMenuSessionTest {
  private final Player player = mock(Player.class);
  private final Inventory top = mock(Inventory.class);
  private final InventoryView view = mock(InventoryView.class);
  private final CreatePortalManager manager = mock(CreatePortalManager.class, CALLS_REAL_METHODS);
  private final CreatePortalInstance session = mock(CreatePortalInstance.class);
  private final CreatePortalListener listener = new CreatePortalListener(manager);

  @BeforeEach
  void open() {
    when(player.getOpenInventory()).thenReturn(view);
    when(view.getTopInventory()).thenReturn(top);
    when(top.getSize()).thenReturn(54);
    when(session.owns(top)).thenReturn(true);
    CreatePortalManager.map.put(player, session);
  }

  @AfterEach
  void resetSessions() {
    CreatePortalManager.map.clear();
  }

  private InventoryClickEvent click(int slot) {
    var event = mock(InventoryClickEvent.class);
    when(event.getWhoClicked()).thenReturn(player);
    when(event.getInventory()).thenReturn(top);
    when(event.getRawSlot()).thenReturn(slot);
    return event;
  }

  @Test
  void blockTransfersAndDragsWithoutLockingThePlayersOwnInventory() {
    var empty = click(1);
    listener.onItemClick(empty);
    verify(empty).setCancelled(true);
    var bottom = click(56);
    listener.onItemClick(bottom);
    verify(bottom, never()).setCancelled(true);
    when(bottom.isShiftClick()).thenReturn(true);
    listener.onItemClick(bottom);
    verify(bottom).setCancelled(true);
    var collect = click(55);
    when(collect.getAction()).thenReturn(InventoryAction.COLLECT_TO_CURSOR);
    listener.onItemClick(collect);
    verify(collect).setCancelled(true);

    var drag = mock(InventoryDragEvent.class);
    when(drag.getWhoClicked()).thenReturn(player);
    when(drag.getInventory()).thenReturn(top);
    when(drag.getRawSlots()).thenReturn(Set.of(55, 56));
    listener.onDrag(drag);
    verify(drag, never()).setCancelled(true);
    when(drag.getRawSlots()).thenReturn(Set.of(53, 54));
    listener.onDrag(drag);
    verify(drag).setCancelled(true);
    var foreign = click(3);
    when(foreign.getInventory()).thenReturn(mock(Inventory.class));
    listener.onItemClick(foreign);
    verify(foreign, never()).setCancelled(true);
  }

  @Test
  void dispatchOnlyAfterTheClickAndWhileTheSamePageIsOpen() {
    var event = click(4);
    when(event.getCurrentItem()).thenReturn(mock(ItemStack.class));
    var queued = new AtomicReference<Runnable>();
    var plugin = mock(Dimensions.class);
    try (var scheduler = mockStatic(DimensionsScheduler.class);
        var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getInstance).thenReturn(plugin);
      scheduler
          .when(
              () ->
                  DimensionsScheduler.runEntityDelayed(
                      same(player), same(plugin), any(), isNull(), eq(1L)))
          .thenAnswer(
              i -> {
                queued.set(i.getArgument(2));
                return null;
              });
      listener.onItemClick(event);
      verify(event).setCancelled(true);
      verify(session, never()).click(any(), anyInt(), anyBoolean(), anyBoolean());
      queued.get().run();
      verify(session).click(top, 4, false, false);
      listener.onItemClick(event);
      when(view.getTopInventory()).thenReturn(mock(Inventory.class));
      queued.get().run();
      when(view.getTopInventory()).thenReturn(top);
      CreatePortalManager.map.put(player, mock(CreatePortalInstance.class));
      queued.get().run();
      verify(session, times(1)).click(top, 4, false, false);
    }
  }

  @Test
  void keepTheReplacementPageAndReleaseClosedOrDisconnectedPlayers() {
    var close = mock(InventoryCloseEvent.class);
    when(close.getPlayer()).thenReturn(player);
    when(close.getInventory()).thenReturn(mock(Inventory.class));
    listener.onClose(close);
    assertSame(session, manager.getInstance(player));
    when(close.getInventory()).thenReturn(top);
    listener.onClose(close);
    assertFalse(manager.hasInstance(player));
    CreatePortalManager.map.put(player, session);
    var quit = mock(PlayerQuitEvent.class);
    when(quit.getPlayer()).thenReturn(player);
    listener.onQuit(quit);
    assertFalse(manager.hasInstance(player));
    assertFalse(manager.click(player, top, 2, false, false));
  }

  @Test
  void reloadOnlyClosesTheMenuOwnedByTheReleasedSession() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
      manager.cancel();
      assertFalse(manager.hasInstance(player));
      verify(player).closeInventory();
      CreatePortalManager.map.put(player, session);
      when(view.getTopInventory()).thenReturn(mock(Inventory.class));
      manager.cancel();
      verify(player, times(1)).closeInventory();
      assertFalse(manager.hasInstance(player));
    }
  }
}
