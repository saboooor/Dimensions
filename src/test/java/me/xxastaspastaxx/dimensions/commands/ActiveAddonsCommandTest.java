package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonManager;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ActiveAddonsCommandTest {
  private final ActiveAddonsCommand command = new ActiveAddonsCommand();
  private final DimensionsAddonManager addons = mock(DimensionsAddonManager.class);

  private DimensionsAddon addon(String name) {
    return new DimensionsAddon(name, "4.0.0", "A portal effect", DimensionsAddonPriority.HIGH) {};
  }

  private String run(String... args) {
    CommandSender sender = mock(ConsoleCommandSender.class);
    command.execute(sender, args);
    var message = ArgumentCaptor.forClass(Component.class);
    verify(sender).sendMessage(message.capture());
    return PlainTextComponentSerializer.plainText().serialize(message.getValue());
  }

  @Test
  void activeProvidersCanBeFilteredAndPagedFromConsole() {
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getAddonManager).thenReturn(addons);
      when(addons.getActiveAddons())
          .thenReturn(
              List.of(
                  addon("Zeta"),
                  addon("Beta"),
                  addon("Alpha"),
                  addon("Four"),
                  addon("Echo"),
                  addon("Cipher")));
      var first = run("addons");
      assertTrue(first.contains("Active add-ons (6)"));
      assertTrue(first.indexOf("Alpha") < first.indexOf("Beta"));
      assertTrue(first.contains("Dimensions 4.0.0"));
      assertTrue(first.contains("HIGH"));
      assertTrue(first.contains("Page 1/2"));
      assertFalse(first.contains("Zeta"));
      assertEquals(first, run("addons", "high"));
      assertEquals(first, run("addons", "4.0.0"));
      var second = run("addons", "Portal", "EFFECT", "2");
      assertTrue(second.contains("Zeta"));
      assertFalse(second.contains("Alpha"));
      assertEquals(second, run("addons", "9999999999999999"));
      assertTrue(run("addons", "broken").contains("No matching active add-ons"));
      assertEquals(List.of("Beta"), command.onTabComplete(null, new String[] {"addons", "bE"}));
      assertEquals(
          List.of("1", "2"), command.onTabComplete(null, new String[] {"addons", "portal", ""}));
      when(addons.getActiveAddons()).thenReturn(List.of());
      assertTrue(run("addons").contains("No add-ons are active"));
      verify(addons, never()).getAddons();
    }
  }

  @Test
  void regularPlayersCannotListProvidersThroughExecutionOrCompletion() {
    var sender = mock(CommandSender.class);
    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class);
        var menus = mockConstruction(PortalsCommand.class)) {
      var registry = mock(CommandMap.class);
      bukkit.when(Bukkit::getCommandMap).thenReturn(registry);
      dimensions.when(Dimensions::getAddonManager).thenReturn(addons);
      var manager = new DimensionsCommandManager(mock(Dimensions.class));
      String[] args = {"addons", ""};
      assertTrue(
          manager.getAdminCommands().stream().anyMatch(ActiveAddonsCommand.class::isInstance));
      assertFalse(manager.getCommands().stream().anyMatch(ActiveAddonsCommand.class::isInstance));
      assertTrue(manager.onTabComplete(sender, null, "dim", args).isEmpty());
      manager.onCommand(sender, null, "dim", new String[] {"addons"});
      verifyNoInteractions(addons);
      when(sender.hasPermission("dimensions.command.addons")).thenReturn(true);
      when(addons.getActiveAddons()).thenReturn(List.of(addon("Particles")));
      assertEquals(List.of("Particles", "1"), manager.onTabComplete(sender, null, "dim", args));
      manager.onCommand(sender, null, "dim", new String[] {"addons"});
      verify(addons, times(2)).getActiveAddons();
    }
  }
}
