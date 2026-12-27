package me.xxastaspastaxx.dimensions.completePortal;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import java.util.List;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PortalEntityBroadcastTest {
  @Test
  void anOlderClientDoesNotSkipLaterViewersOrSendUpdatesToOtherWorlds() {
    var legacy = mock(Player.class);
    var viewer = mock(Player.class);
    var elsewhere = mock(Player.class);
    var world = mock(World.class);
    var location = new Location(world, 2, 64, 3);
    var block = mock(Block.class);
    var data = mock(BlockData.class);
    when(world.getPlayers()).thenReturn(List.of(legacy, viewer));
    when(world.getBlockAt(location)).thenReturn(block);
    when(block.getBlockData()).thenReturn(data);

    try (var bukkit = mockStatic(Bukkit.class);
        var packets = mockStatic(PacketEvents.class);
        var utils = mockStatic(DimensionsUtils.class)) {
      bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(legacy, viewer, elsewhere));
      utils.when(() -> DimensionsUtils.playerSupportsSprites(viewer)).thenReturn(true);
      utils.when(() -> DimensionsUtils.playerSupportsSprites(elsewhere)).thenReturn(true);
      var api = mock(PacketEventsAPI.class);
      when(api.getPlayerManager()).thenReturn(mock(PlayerManager.class));
      packets.when(PacketEvents::getAPI).thenReturn(api);

      // Skip construction of server-specific entity metadata.
      var text = mock(PortalEntityText.class, CALLS_REAL_METHODS);
      doReturn(location).when(text).getLocation();
      text.destroyBroadcast();

      verify(viewer).sendBlockChange(location, data);
      verifyNoInteractions(legacy, elsewhere);
    }
  }

  @Test
  void removingAFakeBlockRevealsTheCurrentBlockWithoutChangingTheWorld() {
    var world = mock(World.class);
    var viewer = mock(Player.class);
    var block = mock(Block.class);
    var placedLater = mock(BlockData.class);
    var display =
        new PortalEntitySolid(new Location(world, 2, 64, 3), mock(BlockData.class), false);
    when(world.getPlayers()).thenReturn(List.of(viewer));
    when(world.getBlockAt(display.getLocation())).thenReturn(block);
    when(block.getBlockData()).thenReturn(placedLater);

    display.destroyBroadcast();

    verify(viewer).sendBlockChange(display.getLocation(), placedLater);
    verify(block).getBlockData();
    verifyNoMoreInteractions(block);
  }
}
