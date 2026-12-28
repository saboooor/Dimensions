package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import me.xxastaspastaxx.dimensions.Dimensions;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.*;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

class PortalMenuTest {
  private final Player player = mock(Player.class);
  private final List<Inventory> inventories = new ArrayList<>();
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;
  private MockedConstruction<ItemStack> items;
  private PortalsCommand command;

  @BeforeEach
  void setup() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    items =
        mockConstruction(
            ItemStack.class,
            (item, context) -> when(item.getItemMeta()).thenReturn(mock(ItemMeta.class)));
    bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
    bukkit
        .when(
            () ->
                Bukkit.createInventory(
                    nullable(InventoryHolder.class), anyInt(), any(Component.class)))
        .thenAnswer(
            call -> {
              var inventory = mock(Inventory.class);
              InventoryHolder holder = call.getArgument(0);
              int size = call.getArgument(1);
              when(inventory.getSize()).thenReturn(size);
              when(inventory.getHolder()).thenReturn(holder);
              when(inventory.getHolder(false)).thenReturn(holder);
              inventories.add(inventory);
              return inventory;
            });
    command = new PortalsCommand("portals", "", new String[0], "", "", true);
  }

  @AfterEach
  void close() {
    items.close();
    dimensions.close();
    bukkit.close();
  }

  private Inventory open() {
    command.execute(player, new String[0]);
    return inventories.getLast();
  }

  private InventoryClickEvent click(Inventory top, int slot) {
    var event = mock(InventoryClickEvent.class);
    when(event.getInventory()).thenReturn(top);
    when(event.getWhoClicked()).thenReturn(player);
    when(event.getClickedInventory()).thenReturn(top);
    when(event.getRawSlot()).thenReturn(slot);
    return event;
  }

  @Test
  void independentViewersNeverShareAMutableMenu() {
    Inventory first = open();
    var other = mock(Player.class);
    command.execute(other, new String[0]);
    Inventory second = inventories.getLast();
    assertNotSame(first, second);
    verify(player).openInventory(first);
    verify(other).openInventory(second);
  }

  @Test
  void emptySlotsStayReadOnlyAcrossCommandReloadsWithoutAPlayerMap() {
    var home = open();
    var local = new PortalsCommand.LocalPage(0, 0).getInventory();
    command.showBrowsePage(player, 0, List.of());
    var browse = inventories.getLast();
    var newListener = new PortalsCommand("portals", "", new String[0], "", "", true);
    for (var inventory : List.of(home, local, browse)) {
      var event = click(inventory, 1);
      newListener.onClick(event);
      verify(event).setCancelled(true);
    }
    var chest = click(mock(Inventory.class), 1);
    newListener.onClick(chest);
    verify(chest, never()).setCancelled(anyBoolean());
  }

  @Test
  void dragsAreCancelledOnlyWhenTheyTouchTheMenu() {
    var top = open();
    var event = mock(InventoryDragEvent.class);
    when(event.getInventory()).thenReturn(top);
    when(event.getRawSlots()).thenReturn(Set.of(9, 10));
    command.onDrag(event);
    verify(event, never()).setCancelled(anyBoolean());
    when(event.getRawSlots()).thenReturn(Set.of(8, 9));
    command.onDrag(event);
    verify(event).setCancelled(true);
    when(event.getInventory()).thenReturn(mock(Inventory.class));
    command.onDrag(event);
    verify(event).setCancelled(true);
  }
}
