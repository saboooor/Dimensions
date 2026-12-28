package me.xxastaspastaxx.dimensions.addons.proxy;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.google.common.io.ByteStreams;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalManager;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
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
  void acceptsBothVerticalAxesAndRectangularHorizontalFramesOnlyWithinBounds() {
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
}
