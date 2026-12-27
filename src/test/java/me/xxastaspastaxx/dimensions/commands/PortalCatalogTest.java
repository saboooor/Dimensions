package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalCatalogTest {
  private final PortalCatalog catalog = new PortalCatalog();
  private final Dimensions plugin = mock(Dimensions.class);
  private final Player first = player();
  private final Player second = player();
  private final ArrayDeque<Runnable> workers = new ArrayDeque<>();
  private final ArrayDeque<Runnable> viewers = new ArrayDeque<>();
  private final List<String> shown = new ArrayList<>();
  private MockedStatic<Dimensions> dimensions;
  private MockedStatic<DimensionsScheduler> scheduler;
  private MockedStatic<PortalsCommand> requests;

  private static Player player() {
    Player player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.isOnline()).thenReturn(true);
    return player;
  }

  @BeforeEach
  void setUp() {
    when(plugin.getLogger()).thenReturn(mock(Logger.class));
    dimensions = mockStatic(Dimensions.class);
    scheduler = mockStatic(DimensionsScheduler.class);
    requests = mockStatic(PortalsCommand.class);
    dimensions.when(Dimensions::getInstance).thenReturn(plugin);
    scheduler
        .when(() -> DimensionsScheduler.runAsync(eq(plugin), any()))
        .thenAnswer(
            call -> {
              workers.add(call.getArgument(1));
              return mock(ScheduledTask.class);
            });
    scheduler
        .when(() -> DimensionsScheduler.runEntityDelayed(any(), eq(plugin), any(), any(), eq(1L)))
        .thenAnswer(
            call -> {
              viewers.add(call.getArgument(2));
              return mock(ScheduledTask.class);
            });
    requests
        .when(() -> PortalsCommand.readStringFromURL(anyString()))
        .thenAnswer(
            call -> {
              String url = call.getArgument(0);
              String file =
                  url.endsWith(first.getUniqueId().toString().replace("-", ""))
                      ? "first"
                      : "second";
              return "{\"7\":{\"file\":\"" + file + "\",\"yml\":\"Enable: true\"}}";
            });
  }

  @AfterEach
  void close() {
    requests.close();
    scheduler.close();
    dimensions.close();
  }

  private void show(Player player, boolean refresh) {
    catalog.show(player, refresh, results -> shown.add(results.getFirst().getFile()));
  }

  @Test
  void catalogUsesTheWebsiteAndLinksToTheSelectedDesign() {
    catalog.show(first, false, results -> shown.add(results.getFirst().getLink()));
    workers.remove().run();
    requests.verify(
        () ->
            PortalsCommand.readStringFromURL(
                "https://dimensions.luminescent.dev/api/portalData.php/?all="
                    + first.getUniqueId().toString().replace("-", "")));
    viewers.remove().run();
    assertEquals(List.of("https://dimensions.luminescent.dev/editor/?portal=7"), shown);
  }

  @Test
  void requestsAreDeferredCoalescedAndCachedPerViewer() {
    show(first, false);
    show(first, false);
    show(second, false);
    requests.verifyNoInteractions();
    assertEquals(2, workers.size());
    workers.removeFirst().run();
    workers.removeFirst().run();
    assertTrue(shown.isEmpty());
    viewers.removeLast().run();
    viewers.removeFirst().run();
    show(first, false);
    show(second, false);
    assertEquals(List.of("second", "first", "first", "second"), shown);
    assertTrue(workers.isEmpty());
    catalog.forget(first.getUniqueId());
    show(first, false);
    assertEquals(1, workers.size());
  }

  @Test
  void aFailedRefreshPreservesTheLastSuccessfulResponse() {
    show(first, false);
    workers.remove().run();
    viewers.remove().run();
    requests
        .when(() -> PortalsCommand.readStringFromURL(anyString()))
        .thenThrow(new IOException("offline"));
    show(first, true);
    workers.remove().run();
    viewers.remove().run();
    show(first, false);
    assertEquals(List.of("first", "first", "first"), shown);
    assertTrue(workers.isEmpty());
  }

  @Test
  void closedMenusDisconnectedViewersAndReloadsDoNotReopenInventories() {
    show(first, false);
    catalog.cancel(first.getUniqueId());
    show(first, false);
    workers.remove().run();
    assertTrue(viewers.isEmpty());
    workers.remove().run();
    catalog.cancel(first.getUniqueId());
    viewers.remove().run();
    show(first, false);
    workers.remove().run();
    when(first.isOnline()).thenReturn(false);
    viewers.remove().run();
    show(second, false);
    workers.remove().run();
    dimensions.when(Dimensions::getCommandManager).thenReturn(mock(DimensionsCommandManager.class));
    viewers.remove().run();
    assertTrue(shown.isEmpty());
  }

  @Test
  void badResponsesDoNotPoisonRetries() {
    requests
        .when(() -> PortalsCommand.readStringFromURL(anyString()))
        .thenReturn("null", "broken", "{\"1\":{\"file\":\"gate\",\"yml\":\"content\"}}");
    for (int i = 0; i < 3; i++) {
      show(first, false);
      workers.remove().run();
      viewers.remove().run();
    }
    assertEquals(List.of("gate"), shown);
  }

  @Test
  void nullLikesDoNotFailCatalogFetchAndBrowsePagePlacesPortalsBySlot() {
    requests
        .when(() -> PortalsCommand.readStringFromURL(anyString()))
        .thenReturn("{\"1\":{\"file\":\"gate\",\"likes\":null,\"yml\":\"Enable: true\"}}");
    show(first, false);
    workers.remove().run();
    viewers.remove().run();
    assertEquals(List.of("gate"), shown);

    HashMap<String, Object> row = new HashMap<>();
    row.put("file", "dup");
    row.put("likes", null);
    row.put("block", "UNKNOWN");
    row.put("yml", "Enable: true");
    List<CachedPortal> portals =
        List.of(CachedPortal.create("1", row), CachedPortal.create("2", row));
    Inventory menu = mock(Inventory.class);
    Inventory browse = mock(Inventory.class);
    ItemMeta meta = mock(ItemMeta.class);
    try (var bukkit = mockStatic(Bukkit.class);
        var items =
            mockConstruction(
                ItemStack.class, (item, ctx) -> when(item.getItemMeta()).thenReturn(meta))) {
      bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
      bukkit
          .when(() -> Bukkit.createInventory(eq(null), eq(9), any(Component.class)))
          .thenReturn(menu);
      bukkit
          .when(() -> Bukkit.createInventory(eq(null), eq(54), any(Component.class)))
          .thenReturn(browse);
      PortalsCommand command = new PortalsCommand("portals", "", new String[0], "", "", false);
      command.showBrowsePage(first, 0, portals);
      verify(browse).setItem(eq(0), any(ItemStack.class));
      verify(browse).setItem(eq(1), any(ItemStack.class));
      verify(browse, never()).addItem(any(ItemStack.class));
    }
  }
}
