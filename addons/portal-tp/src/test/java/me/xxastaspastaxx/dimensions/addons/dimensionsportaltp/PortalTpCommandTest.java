package me.xxastaspastaxx.dimensions.addons.dimensionsportaltp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommandManager;
import me.xxastaspastaxx.dimensions.commands.PortalsCommand;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PortalTpCommandTest {
  private final Player sender = mock(Player.class);
  private final CustomPortalManager types = mock(CustomPortalManager.class);
  private DimensionsCommandManager manager;
  private MockedStatic<Bukkit> bukkit;
  private MockedStatic<Dimensions> dimensions;

  @BeforeEach
  void start() {
    bukkit = mockStatic(Bukkit.class);
    dimensions = mockStatic(Dimensions.class);
    var registry = mock(CommandMap.class);
    bukkit.when(Bukkit::getCommandMap).thenReturn(registry);
    var plugin = mock(Dimensions.class);
    try (var ignored = mockConstruction(PortalsCommand.class)) {
      manager = new DimensionsCommandManager(plugin);
      when(ignored.constructed().getFirst().getPermission())
          .thenReturn("dimensions.command.portals");
    }
    dimensions.when(Dimensions::getCommandManager).thenReturn(manager);
    dimensions.when(Dimensions::getCustomPortalManager).thenReturn(types);
    new DimensionsPortalTp().onEnable(plugin);
  }

  @AfterEach
  void stop() {
    dimensions.close();
    bukkit.close();
  }

  @Test
  void permissionGatesDiscoveryAndExecutionThroughTheRealCommandManager() {
    String[] args = {"tpToClosest", "gate", "someone"};
    assertFalse(
        manager.onTabComplete(sender, null, "dim", new String[] {""}).contains("tpToClosest"));
    manager.onCommand(sender, null, "dim", args);
    verifyNoInteractions(types);
    when(sender.hasPermission("dimensions.command.tpToClosest")).thenReturn(true);
    assertTrue(
        manager.onTabComplete(sender, null, "dim", new String[] {""}).contains("tpToClosest"));
    manager.onCommand(sender, null, "dim", args);
    verify(types).getCustomPortal("gate");
  }

  @Test
  void extraArgumentsNeverFallBackToMovingTheSender() {
    when(sender.hasPermission(anyString())).thenReturn(true);
    manager.onCommand(sender, null, "dim", new String[] {"tpToClosest", "gate", "Alex", "typo"});
    verifyNoInteractions(types);
    verify(sender).sendMessage(contains("<portalName>"));
  }

  @Test
  void explicitTargetsRequireTheExactOnlineName() {
    when(sender.hasPermission(anyString())).thenReturn(true);
    when(types.getCustomPortal("gate")).thenReturn(mock(CustomPortal.class));
    manager.onCommand(sender, null, "dim", new String[] {"tpToClosest", "gate", "Alex"});
    bukkit.verify(() -> Bukkit.getPlayerExact("Alex"));
    bukkit.verify(() -> Bukkit.getPlayer("Alex"), never());
    verify(sender).sendMessage(contains("player"));
  }
}
