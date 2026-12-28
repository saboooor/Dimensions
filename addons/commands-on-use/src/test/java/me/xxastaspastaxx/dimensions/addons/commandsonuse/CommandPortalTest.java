package me.xxastaspastaxx.dimensions.addons.commandsonuse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class CommandPortalTest {
  @Test
  void quotedCommandOnlyPortalsKeepTeleportationOff() {
    var type = mock(CustomPortal.class);
    var config = new YamlConfiguration();
    config.set("Addon.Commands", List.of("say hello"));
    config.set("Addon.DisableTeleport", "true");
    new DimensionsCommandsOnUse().registerPortal(config, type);
    assertEquals(true, DimensionsAddon.getOption(type, "disableTp"));
  }

  @Test
  void aCancelledCommandUseCannotSuppressTheNextPlayer() {
    var portal = mock(CompletePortal.class);
    var addon = new DimensionsCommandsOnUse();
    DimensionsAddon.setOption(portal, "disableTp", true);
    var first = new CustomPortalUseEvent(portal, mock(Entity.class), portal, new ArrayList<>());
    addon.onPortalUse(first);
    assertTrue(first.isTeleportDisabled());
    assertNull(first.getDestinationPortal());
    assertFalse(first.isCancelled());
    first.setCancelled(true);
    DimensionsAddon.setOption(portal, "disableTp", null);
    var next = new CustomPortalUseEvent(portal, mock(Entity.class), portal, new ArrayList<>());
    addon.onPortalUse(next);
    addon.postPortalUse(next);
    assertFalse(next.isTeleportDisabled());
    assertSame(portal, next.getDestinationPortal());
    verify(portal, never()).pushToHold(any());
    verify(portal, never()).setTag(any(), any());
    verify(portal, never()).getDestinationLocation(any(), any());
  }

  @Test
  void malformedEntriesCannotHideLaterCommandsOrChangeTheirSender() {
    var portal = portal();
    var player = mock(Player.class);
    var id = UUID.randomUUID();
    when(player.getName()).thenReturn("Steve");
    when(player.getUniqueId()).thenReturn(id);
    DimensionsAddon.setOption(
        portal,
        "commandsOnUse",
        List.of(
            "player",
            "console;true",
            "player;true;",
            "player;(broken;bad",
            "player;false;ignored",
            "player;true;tell %entity% %portal%; %entityID%",
            "player;%entityID%==" + id + ";last %destinationWorld%"));
    new DimensionsCommandsOnUse().postPortalUse(new CustomPortalUseEvent(portal, player, portal));
    verify(player).performCommand("tell Steve red;blue; " + id);
    verify(player).performCommand("last spawn");
    verify(player, times(2)).performCommand(anyString());
  }

  @Test
  void aMobHasItsOwnUuidAndCannotExecutePlayerCommands() {
    var portal = portal();
    var mob = mock(Entity.class);
    var id = UUID.randomUUID();
    when(mob.getType()).thenReturn(EntityType.IRON_GOLEM);
    when(mob.getUniqueId()).thenReturn(id);
    var console = mock(ConsoleCommandSender.class);
    DimensionsAddon.setOption(
        portal,
        "commandsOnUse",
        List.of("player;true;ignored", "console;true;say %entity% %entityID%"));
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getConsoleSender).thenReturn(console);
      new DimensionsCommandsOnUse().postPortalUse(new CustomPortalUseEvent(portal, mob, portal));
      bukkit.verify(() -> Bukkit.dispatchCommand(console, "say iron golem " + id));
    }
  }

  private static CompletePortal portal() {
    var portal = mock(CompletePortal.class);
    var type = mock(CustomPortal.class);
    var geometry = mock(PortalGeometry.class);
    var world = mock(World.class);
    when(world.getName()).thenReturn("spawn");
    when(type.getPortalId()).thenReturn("test");
    when(type.getDisplayName()).thenReturn("red;blue");
    when(portal.getCustomPortal()).thenReturn(type);
    var location = mock(Location.class);
    when(location.getWorld()).thenReturn(world);
    when(portal.getCenter()).thenReturn(location);
    when(portal.getPortalGeometry()).thenReturn(geometry);
    return portal;
  }
}
