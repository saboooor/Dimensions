package me.xxastaspastaxx.dimensions.addons.proxy;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.common.io.ByteStreams;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalGeometry;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class ProxyMessageTest {
  private final DimensionsProxy addon = new DimensionsProxy();
  private final CustomPortal type = mock(CustomPortal.class);
  private final Player player = mock(Player.class);

  private void receive(String... fields) {
    var out = ByteStreams.newDataOutput();
    for (var field : fields) out.writeUTF(field);
    addon.onPluginMessageReceived("dimensions:addons", player, out.toByteArray());
  }

  @Test
  void destinationMustAllowTheIncomingFrameOrientation() {
    var min = new Vector(1, 63, 2);
    var vertical = new Vector(4, 67, 2);
    var horizontal = new Vector(4, 63, 7);
    when(type.getMaximumWidth()).thenReturn(12);
    when(type.getMaximumHeight()).thenReturn(12);
    assertTrue(DimensionsProxy.validFrame(type, min, vertical));
    assertFalse(DimensionsProxy.validFrame(type, min, horizontal));
    DimensionsAddon.setOption(type, "horizontalPortal", "true");
    assertFalse(DimensionsProxy.validFrame(type, min, vertical));
    assertTrue(DimensionsProxy.validFrame(type, min, horizontal));
    DimensionsAddon.setOption(type, "horizontalPortal", "both");
    assertTrue(DimensionsProxy.validFrame(type, min, vertical));
    assertTrue(DimensionsProxy.validFrame(type, min, horizontal));
  }

  @Test
  void remoteFramesMustFitBothTheConfiguredLimitsAndTheGeometryFormat() {
    DimensionsAddon.setOption(type, "horizontalPortal", "both");
    var min = new Vector();
    when(type.getMinimumWidth()).thenReturn(5);
    when(type.getMinimumHeight()).thenReturn(6);
    when(type.getMaximumWidth()).thenReturn(999);
    when(type.getMaximumHeight()).thenReturn(999);
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(3, 6, 0)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(0, 4, 6)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(5, 0, 3)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(0, 128, 8)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(128, 0, 6)));
    assertTrue(DimensionsProxy.validFrame(type, min, new Vector(4, 5, 0)));
    assertTrue(DimensionsProxy.validFrame(type, min, new Vector(127, 0, 127)));
  }

  @Test
  void acceptsBothVerticalAxesAndRectangularHorizontalFramesOnlyWithinBounds() {
    DimensionsAddon.setOption(type, "horizontalPortal", "both");
    var min = new Vector(-3, 60, 4);
    when(type.getMaximumWidth()).thenReturn(8);
    when(type.getMaximumHeight()).thenReturn(10);
    assertTrue(DimensionsProxy.validFrame(type, min, new Vector(1, 65, 4)));
    assertTrue(DimensionsProxy.validFrame(type, min, new Vector(-3, 65, 8)));
    assertTrue(DimensionsProxy.validFrame(type, min, new Vector(1, 60, 10)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(1, 65, 8)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(5, 65, 4)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(-8, 65, 4)));
    assertFalse(DimensionsProxy.validFrame(type, min, new Vector(-3, 70, 8)));
  }

  @Test
  void staleLinksAndMalformedPacketsDoNotTouchUnrelatedPortals() {
    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class)) {
      var manager = mock(CompletePortalManager.class);
      dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
      String address = "server, world, 1, 2, 3";
      receive("LinkPortal", address, address);
      receive("LinkPortal", "server, world, NaN, 2, 3", address);
      receive("LinkPortal", "invalid");
      receive("UsePortalSpigot", "invalid id");
      verifyNoInteractions(manager);
      bukkit.when(() -> Bukkit.getWorld("world")).thenReturn(mock(World.class));
      receive("LinkPortal", address, address);
      var portal = mock(CompletePortal.class);
      when(manager.getCompletePortal(any(), eq(true), eq(true))).thenReturn(portal);
      receive("LinkPortal", address, address);
      verify(portal, never()).setTag(any(), any());
      DimensionsAddon.setOption(portal, "bungeeServer", true);
      receive("LinkPortal", address, address);
      verify(portal).setTag("bungeeLink", "server, world, 1.0, 2.0, 3.0");
      verify(portal).setLinkedPortal(portal);
    }
  }

  @Test
  void unloadedWorldOrInvalidGeometryNeverQueuesAnArrival() {
    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class)) {
      var manager = mock(CustomPortalManager.class);
      dimensions.when(Dimensions::getCustomPortalManager).thenReturn(manager);
      when(manager.getCustomPortal("gate")).thenReturn(type);
      when(type.isEnabled()).thenReturn(true);
      when(type.getMaximumWidth()).thenReturn(8);
      when(type.getMaximumHeight()).thenReturn(10);
      DimensionsAddon.setOption(type, "bungeeServer", true);
      DimensionsAddon.setOption(type, "bungeeTPWorld", "missing");
      var uuid = UUID.randomUUID();
      for (var corner : new String[] {"1,2", "NaN,1,3", "1,2.6,3", "1,2,3"}) {
        receive(
            "UsePortalSpigot",
            uuid.toString(),
            "gate",
            "null",
            "srv, world, 3, 4, 3",
            corner,
            "5,7,3");
      }
      bukkit.verify(() -> Bukkit.getWorld("missing"));
      bukkit.verify(() -> Bukkit.getPlayer(uuid), never());
      verifyNoInteractions(player);
    }
  }

  @Test
  void aJoinDuringDeliverySchedulesOneArrivalWithoutMovingThePlayerToTheOrigin() {
    var world = mock(World.class);
    when(world.getName()).thenReturn("destination");
    var id = UUID.randomUUID();
    when(player.getUniqueId()).thenReturn(id);
    when(player.isOnline()).thenReturn(true);
    var join = mock(PlayerJoinEvent.class);
    when(join.getPlayer()).thenReturn(player);
    var manager = mock(CustomPortalManager.class);
    when(manager.getCustomPortal("gate")).thenReturn(type);
    when(type.isEnabled()).thenReturn(true);
    when(type.getMaximumHeight()).thenReturn(8);
    when(type.getMaximumWidth()).thenReturn(8);
    DimensionsAddon.setOption(type, "bungeeServer", true);
    DimensionsAddon.setOption(type, "bungeeTPWorld", "destination");

    try (var bukkit = mockStatic(Bukkit.class);
        var dimensions = mockStatic(Dimensions.class);
        var geometry = mockStatic(PortalGeometry.class);
        var portals =
            mockConstruction(
                CompletePortal.class,
                (portal, context) -> when(portal.getWorld()).thenReturn(world))) {
      dimensions.when(Dimensions::getCustomPortalManager).thenReturn(manager);
      geometry
          .when(() -> PortalGeometry.getPortalGeometry(type))
          .thenReturn(mock(PortalGeometry.class));
      bukkit.when(() -> Bukkit.getWorld("destination")).thenReturn(world);
      bukkit
          .when(() -> Bukkit.getPlayer(id))
          .thenAnswer(
              i -> {
                addon.onPlayerJoin(join);
                return player;
              });
      receive(
          "UsePortalSpigot",
          id.toString(),
          "gate",
          "null",
          "srv, world, 3, 4, 3",
          "1,2,3",
          "5,7,3");
      addon.onPlayerJoin(join);
      assertEquals(1, portals.constructed().size());
      var temporary = portals.constructed().getFirst();
      verify(temporary).setDestinationOverride("destination", null);
      verify(temporary).handleEntityImmediately(player);
      verify(player, never()).setGameMode(any());
      verify(player, never()).teleport(any(org.bukkit.Location.class));
    }
  }
}
