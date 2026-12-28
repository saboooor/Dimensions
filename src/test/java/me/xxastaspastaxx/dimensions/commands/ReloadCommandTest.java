package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalLoader.LoadReport;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.ConsoleCommandSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ReloadCommandTest {
  private String reload(LoadReport report) {
    var plugin = mock(Dimensions.class);
    var manager = mock(CustomPortalManager.class);
    var sender = mock(ConsoleCommandSender.class);
    try (var dimensions = mockStatic(Dimensions.class)) {
      dimensions.when(Dimensions::getInstance).thenReturn(plugin);
      dimensions.when(Dimensions::getCustomPortalManager).thenReturn(manager);
      when(manager.getLoadReport()).thenReturn(report);
      new ReloadCommand("reload", "", new String[0], "", "", true)
          .execute(sender, new String[] {"reload"});
      var order = inOrder(plugin, manager);
      order.verify(plugin).reload();
      order.verify(manager).getLoadReport();
      var captor = ArgumentCaptor.forClass(Component.class);
      verify(sender).sendMessage(captor.capture());
      return PlainTextComponentSerializer.plainText().serialize(captor.getValue());
    }
  }

  @Test
  void distinguishesDisabledTypesFromFailures() {
    String result = reload(new LoadReport(true, 0, 2, List.of()));
    assertTrue(result.contains("Reload complete"));
    assertTrue(result.contains("0 enabled, 2 disabled"));
    assertFalse(result.contains("skipped"));
  }

  @Test
  void showsABoundedListOfSkippedFilesAndDirectsAdminsToTheConsole() {
    String result =
        reload(new LoadReport(true, 3, 2, List.of("a.yml", "b.yml", "c.yml", "d.yml", "e.yml")));
    assertTrue(result.contains("5 skipped files"));
    assertTrue(result.contains("a.yml, b.yml, c.yml and 2 more"));
    assertTrue(result.contains("3 enabled, 2 disabled"));
    assertFalse(result.contains("d.yml"));
    assertTrue(result.contains("console"));
    String one = reload(new LoadReport(true, 1, 0, List.of("bad.yaml")));
    assertTrue(one.contains("1 skipped file (bad.yaml)"));
  }

  @Test
  void unreadableDirectoryNeverReportsSuccess() {
    String result = reload(new LoadReport(false, 0, 0, List.of()));
    assertTrue(result.contains("Could not read the portal directory"));
    assertFalse(result.contains("Reload complete"));
  }
}
