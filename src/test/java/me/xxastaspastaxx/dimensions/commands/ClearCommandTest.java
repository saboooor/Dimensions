package me.xxastaspastaxx.dimensions.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ClearCommandTest {
  private final ClearCommand command =
      new ClearCommand(
          "clear", "<all/world/portal> [--dry-run]", new String[] {"clr"}, "", "", true);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);

  private static CompletePortal portal(String worldName, String id) {
    World world = mock(World.class);
    when(world.getName()).thenReturn(worldName);
    CustomPortal type = mock(CustomPortal.class);
    when(type.getPortalId()).thenReturn(id);
    CompletePortal portal = mock(CompletePortal.class);
    when(portal.getWorld()).thenReturn(world);
    when(portal.getCustomPortal()).thenReturn(type);
    return portal;
  }

  private String run(String... args) {
    CommandSender sender = mock(CommandSender.class);
    try (var plugin = mockStatic(Dimensions.class)) {
      plugin.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      command.execute(sender, args);
    }
    ArgumentCaptor<Component> message = ArgumentCaptor.forClass(Component.class);
    verify(sender).sendMessage(message.capture());
    return PlainTextComponentSerializer.plainText().serialize(message.getValue());
  }

  @Test
  void dryRunCountsAllWorldAndPortalIdWithoutFiringRemovals() {
    var portals =
        new ArrayList<>(
            List.of(portal("overworld", "gate"), portal("gate", "other"), portal("end", "other")));
    when(manager.getCompletePortals()).thenReturn(portals);
    assertTrue(run("clear", "all", "--dry-run").contains("matched 3."));
    assertTrue(run("clr", "GaTe", "--dry-run").contains("matched 2."));
    assertTrue(run("clear", "end", "--DRY-RUN").contains("matched 1."));
    assertTrue(run("clear", "none", "--dry-run").contains("matched 0."));
    verify(manager, never()).removePortal(any(), any(), any());
    assertEquals(3, portals.size());
  }

  @Test
  void normalRemovalReportsCancellationsAndSkipsUnrelatedPortals() {
    var byId = portal("overworld", "gate");
    var byWorld = portal("gate", "other");
    var unrelated = portal("end", "other");
    when(manager.getCompletePortals())
        .thenReturn(new ArrayList<>(List.of(byId, byWorld, unrelated)));
    when(manager.removePortal(byId, CustomPortalDestroyCause.PLUGIN, null)).thenReturn(true);
    assertTrue(run("clear", "gate").contains("Removed 1 of 2"));
    verify(manager).removePortal(byId, CustomPortalDestroyCause.PLUGIN, null);
    verify(manager).removePortal(byWorld, CustomPortalDestroyCause.PLUGIN, null);
    verify(manager, never()).removePortal(eq(unrelated), any(), any());
  }

  @Test
  void invalidFlagsAreSafeAndThePreviewIsDiscoverable() {
    assertTrue(run("clear", "all", "--dry").contains("Usage:"));
    assertTrue(run("clear", "--dry-run").contains("Usage:"));
    assertTrue(run("clear", "all", "--dry-run", "extra").contains("Usage:"));
    assertTrue(run("clear").contains("Usage:"));
    verifyNoInteractions(manager);
    assertEquals(
        List.of("--dry-run"), command.onTabComplete(null, new String[] {"clr", "all", "--dr"}));
    assertTrue(command.onTabComplete(null, new String[] {"clear", "all", "oops"}).isEmpty());
  }
}
