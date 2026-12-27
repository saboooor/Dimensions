package me.xxastaspastaxx.dimensions.gui.player;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.papermc.paper.plugin.configuration.PluginMeta;
import java.util.ArrayList;
import java.util.Collections;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPlayerGUIAction;
import me.xxastaspastaxx.dimensions.builder.CreatePortalInstance;
import me.xxastaspastaxx.dimensions.commands.InfoCommand;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import me.xxastaspastaxx.dimensions.gui.DimensionsGUIType;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

class PortalMenuTest {
  @Test
  void menuOpensBeforeSelectionAndEachVisibleActionRunsAtItsOwnSlot() {
    var player = mock(Player.class);
    var manager = mock(CustomPortalManager.class);
    var portal = mock(CustomPortal.class);
    when(portal.getOutsideMaterial()).thenReturn(Material.OBSIDIAN);
    when(portal.getDisplayName()).thenReturn("Gate");
    var portals = new ArrayList<>(Collections.nCopies(45, portal));
    when(manager.getCustomPortals()).thenReturn(portals);
    var actions = new ArrayList<DimensionsAddonPlayerGUIAction>();
    when(portal.getAddonPlayerGUIActions()).thenReturn(actions);
    for (int i = 0; i < 40; i++) {
      var action = mock(DimensionsAddonPlayerGUIAction.class);
      var item = mock(ItemStack.class);
      when(action.getItemStack()).thenReturn(item);
      actions.add(action);
    }

    var meta = mock(ItemMeta.class);
    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class);
        var items =
            mockConstruction(
                ItemStack.class, (item, context) -> when(item.getItemMeta()).thenReturn(meta))) {
      dimensions.when(Dimensions::getCustomPortalManager).thenReturn(manager);
      bukkit
          .when(() -> Bukkit.createInventory(same(player), eq(54), any(Component.class)))
          .thenAnswer(
              i -> {
                var inv = mock(Inventory.class);
                when(inv.getSize()).thenReturn(54);
                when(inv.getContents()).thenReturn(new ItemStack[54]);
                return inv;
              });
      var session = new CreatePortalInstance(player, true);
      var main = (DimensionsPlayerMainGUI) session.guiMap.get(DimensionsGUIType.PLAYER_MAIN);
      var details = (DimensionsPlayerPortalGUI) session.guiMap.get(DimensionsGUIType.PLAYER_PORTAL);
      assertNull(session.selectedPortal);
      verify(player).openInventory(main.inventory);
      assertEquals(0, main.maxPage);
      main.handleClick(0, false, false);
      assertSame(portal, session.selectedPortal);
      assertEquals(1, details.maxPage);
      for (int page = 0; page < 2; page++) {
        for (int i = 0; i < 20; i++) {
          int slot = 9 * (i / 4) + 5 + i % 4;
          var action = actions.get(page * 20 + i);
          verify(details.inventory).setItem(slot, action.getItemStack());
          details.handleClick(slot, false, false);
          verify(action).execute(player, portal);
        }
        details.handleClick(52, false, false);
      }
      assertEquals(1, details.page);
      actions.clear();
      details.open();
      assertEquals(0, details.page);
      details.handleClick(5, false, false);
      verify(details.inventory).clear(5);
      portals.add(portal);
      main.open();
      main.handleClick(50, false, false);
      assertEquals(1, main.page);
      portals.clear();
      main.open();
      assertEquals(0, main.page);
    }
  }

  @Test
  void consoleReceivesTheVersionWhenThePlayerMenuIsEnabled() {
    var sender = mock(ConsoleCommandSender.class);
    var plugin = mock(Dimensions.class);
    var meta = mock(PluginMeta.class);
    when(plugin.getPluginMeta()).thenReturn(meta);
    when(meta.getVersion()).thenReturn("4.0.0");
    boolean saved = DimensionsSettings.showPortalsToPlayers;
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getInstance).thenReturn(plugin);
      DimensionsSettings.showPortalsToPlayers = true;
      var info = new InfoCommand("info", "", new String[0], "", "none", false);
      info.execute(sender, new String[] {"info"});
      verify(sender)
          .sendMessage(DimensionsSettings.getPrefix().append(Component.text("Version 4.0.0")));
    } finally {
      DimensionsSettings.showPortalsToPlayers = saved;
    }
  }
}
