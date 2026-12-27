package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import me.xxastaspastaxx.dimensions.Dimensions;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

class CommandRegistrationTest {
  @Test
  void reloadReusesTheRootAndRoutesAliasesAndCompletionsToTheNewManager() {
    Dimensions plugin = mock(Dimensions.class);
    CommandSender sender = mock(CommandSender.class);
    CommandMap registry = mock(CommandMap.class);
    AtomicReference<Command> root = new AtomicReference<>();
    when(registry.register(eq("dimensions"), any(Command.class)))
        .thenAnswer(
            call -> {
              root.set(call.getArgument(1));
              return true;
            });
    when(registry.getCommand("dimensions:dimensions")).thenAnswer(call -> root.get());

    try (var bukkit = mockStatic(Bukkit.class);
        var menus =
            mockConstruction(
                PortalsCommand.class,
                (menu, context) -> {
                  when(menu.isThisCommand("portals")).thenReturn(true);
                  when(menu.getPermission()).thenReturn("none");
                  when(menu.onTabComplete(eq(sender), any()))
                      .thenReturn(List.of("menu" + context.getCount()));
                })) {
      bukkit.when(Bukkit::getCommandMap).thenReturn(registry);
      new DimensionsCommandManager(plugin);
      Command original = root.get();
      assertTrue(original.getAliases().contains("dim"));
      new DimensionsCommandManager(plugin);
      new DimensionsCommandManager(plugin);

      verify(registry).register(eq("dimensions"), any(Command.class));
      String[] args = {"portals"};
      assertTrue(original.execute(sender, "dim", args));
      assertTrue(original.execute(sender, "dimensions", args));
      assertEquals(
          List.of("menu3"), original.tabComplete(sender, "dim", new String[] {"portals", ""}));
      verify(menus.constructed().get(0), never()).execute(any(), any());
      verify(menus.constructed().get(1), never()).execute(any(), any());
      verify(menus.constructed().get(2), org.mockito.Mockito.times(2)).execute(sender, args);
    }
  }
}
