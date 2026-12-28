package me.xxastaspastaxx.dimensions.customportal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.junit.jupiter.api.Test;

class PortalBlockStateTest {
  private static BlockData state(String name) {
    var data = mock(BlockData.class);
    when(data.getAsString(false)).thenReturn(name);
    return data;
  }

  @Test
  void packetIdsPreserveBothAxesInTheServerVersionRegistry() {
    var data =
        new BlockData[] {
          state("minecraft:nether_portal[axis=x]"), state("minecraft:nether_portal[axis=z]")
        };
    var material = mock(Material.class);
    when(material.isSolid()).thenReturn(true);
    var server = mock(ServerManager.class);
    var api =
        mock(
            PacketEventsAPI.class,
            withSettings().useConstructor().defaultAnswer(CALLS_REAL_METHODS));
    when(api.getServerManager()).thenReturn(server);
    try (var packets = mockStatic(PacketEvents.class)) {
      packets.when(PacketEvents::getAPI).thenReturn(api);
      for (var version :
          List.of(ServerVersion.V_1_21, ServerVersion.V_1_21_4, ServerVersion.V_1_21_8)) {
        when(server.getVersion()).thenReturn(version);
        var ids = CustomPortalLoader.createCombinedID(data, material);
        assertNotEquals(ids[0], ids[1]);
        for (int axis = 0; axis < 2; axis++) {
          assertTrue(ids[axis] > 0);
          var decoded = WrappedBlockState.getByGlobalId(version.toClientVersion(), ids[axis]);
          assertEquals(
              data[axis].getAsString(false),
              "minecraft:" + decoded.toString().replace("minecraft:", ""));
        }
      }
      var portal = mock(CustomPortal.class, CALLS_REAL_METHODS);
      var incoming = mock(BlockData.class);
      when(incoming.getMaterial()).thenReturn(material);
      when(incoming.clone()).thenReturn(data[0], data[1]);
      portal.setInsideBlockData(incoming);
      int first = portal.getCombinedID(false);
      int second = portal.getCombinedID(true);
      var unknown = state("minecraft:unknown_block");
      when(incoming.clone()).thenReturn(data[1], unknown);
      assertThrows(IllegalArgumentException.class, () -> portal.setInsideBlockData(incoming));
      assertSame(data[0], portal.getInsideBlockData(false));
      assertSame(data[1], portal.getInsideBlockData(true));
      assertEquals(first, portal.getCombinedID(false));
      assertEquals(second, portal.getCombinedID(true));
    }
  }

  @Test
  void packetFreeInteriorsDoNotNeedAnyStateLookup() {
    var material = mock(Material.class);
    var data = mock(BlockData.class);
    assertArrayEquals(
        new int[2], CustomPortalLoader.createCombinedID(new BlockData[] {data, data}, material));
    verifyNoInteractions(data);
  }
}
