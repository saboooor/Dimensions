package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.commands.PortalsCommand.LocalPage;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.junit.jupiter.api.Test;

class LocalPortalPageTest {
  @Test
  void emptyAndExactlyFullPagesHaveNoNavigationTargets() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      for (int count : new int[] {0, 1, 45}) {
        var page = new LocalPage(0, count);
        bukkit.verify(
            () ->
                Bukkit.createInventory(
                    same(page), eq(54), eq(Component.text("My portals | Page 1/1"))));
        assertEquals(0, page.target(45));
        assertEquals(0, page.target(53));
      }
    }
  }

  @Test
  void navigationUsesOnlyTheArrowSlotsAndClampsStalePageRequests() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      var inventory = mock(Inventory.class);
      bukkit
          .when(() -> Bukkit.createInventory(any(LocalPage.class), eq(54), any(Component.class)))
          .thenReturn(inventory);
      var first = new LocalPage(-1, 91);
      assertSame(inventory, first.getInventory());
      assertEquals(0, first.target(45));
      assertEquals(1, first.target(53));
      var middle = new LocalPage(1, 91);
      for (int slot = 0; slot < 54; slot++)
        assertEquals(slot == 45 ? 0 : slot == 53 ? 2 : 1, middle.target(slot));
      var last = new LocalPage(2, 90);
      assertEquals(0, last.target(45));
      assertEquals(1, last.target(53));
      var emptyAfterReload = new LocalPage(2, 0);
      assertEquals(0, emptyAfterReload.target(53));
    }
  }
}
