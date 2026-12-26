package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CommandListingTest {
  private final DimensionsCommandManager manager = mock(DimensionsCommandManager.class);
  private final HelpCommand help =
      new HelpCommand("help", "", new String[] {"h"}, "List commands", "none", false);
  private final AdminHelpCommand admin =
      new AdminHelpCommand("adminHelp", "", new String[] {"ah"}, "Admin help", "", false);
  private final PermissionsCommand perms =
      new PermissionsCommand("permissions", "", new String[] {"perms"}, "Permissions", "", true);
  private final AdminPermissionsCommand adminPerms =
      new AdminPermissionsCommand(
          "adminPermissions", "", new String[] {"aperms"}, "Admin permissions", "", true);

  private ArrayList<DimensionsCommand> commands(String name, int count, boolean privileged) {
    var commands = new ArrayList<DimensionsCommand>();
    for (int i = 1; i <= count; i++) {
      commands.add(
          new HelpCommand(
              name + i,
              "<id>",
              new String[] {"gate" + i},
              "Manage portal " + i,
              "dimensions.node." + i,
              privileged));
    }
    return commands;
  }

  private String run(DimensionsCommand command, String... args) {
    CommandSender sender = mock(CommandSender.class);
    command.execute(sender, args);
    var message = ArgumentCaptor.forClass(Component.class);
    verify(sender).sendMessage(message.capture());
    return PlainTextComponentSerializer.plainText().serialize(message.getValue());
  }

  @Test
  void eachListSearchesOnlyItsRegistryAndDisplaysTheCorrectColumn() {
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCommandManager).thenReturn(manager);
      when(manager.getCommands()).thenReturn(commands("view", 3, false));
      when(manager.getAdminCommands()).thenReturn(commands("edit", 3, true));
      String text = run(help, "h", "GATE2");
      assertTrue(text.contains("/dim view2 <id> - Manage portal 2"));
      assertFalse(text.contains("/dim view1"));
      assertTrue(run(admin, "ah", "MANAGE", "portal", "2", "1").contains("/dim edit2"));
      assertTrue(run(perms, "perms", "NODE.3").contains("/dim view3 <id> - dimensions.node.3"));
      assertTrue(
          run(adminPerms, "aperms", "edit1").contains("/dim edit1 <id> - dimensions.node.1"));
      assertTrue(run(help, "help", "edit").contains("No matching commands."));
      assertTrue(run(adminPerms, "aperms", "view").contains("No matching commands."));
    }
  }

  @Test
  void filtersBeforePaginatingAndUsesTheSameMatchesForTabCompletion() {
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCommandManager).thenReturn(manager);
      var list = commands("view", 4, false);
      list.addAll(commands("warp", 7, false));
      when(manager.getCommands()).thenReturn(list);
      String page = run(help, "help", "warp", "2");
      assertTrue(page.contains("Page 2/2"));
      assertTrue(page.contains("/dim warp6"));
      assertTrue(page.contains("/dim warp7"));
      assertFalse(page.contains("/dim warp5"));
      assertEquals(List.of("1", "2"), help.onTabComplete(null, new String[] {"h", "warp", ""}));
      assertEquals(List.of("1", "2", "3"), help.onTabComplete(null, new String[] {"h", ""}));
      assertEquals(List.of("view2"), help.onTabComplete(null, new String[] {"help", "VIEW2"}));
      assertTrue(help.onTabComplete(null, new String[] {"help", "unknown", ""}).isEmpty());
    }
  }

  @Test
  void numericPagesRemainCompatibleAndOutOfRangePagesStayInBounds() {
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getCommandManager).thenReturn(manager);
      when(manager.getAdminCommands()).thenReturn(commands("edit", 10, true));
      for (String value : List.of("0", "-1", "-2147483648", "-999999999999999")) {
        assertEquals(run(admin, "ah"), run(admin, "ah", value));
      }
      String page = run(admin, "ah", "2");
      assertTrue(page.contains("Page 2/2"));
      assertFalse(page.contains("/dim edit5"));
      assertTrue(page.contains("/dim edit10"));
      assertEquals(page, run(admin, "ah", "2147483647"));
      assertEquals(page, run(admin, "ah", "999999999999999"));
      when(manager.getAdminCommands()).thenReturn(new ArrayList<>());
      assertTrue(run(admin, "ah", "2").contains("No matching commands."));
    }
  }
}
