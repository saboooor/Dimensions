package me.xxastaspastaxx.dimensions.completePortal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import java.util.ArrayList;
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

  @Test
  void oneViewerSnapshotAndClientCheckCoverTheWholeInterior() {
    var world = mock(World.class);
    var legacy = mock(Player.class);
    var alsoLegacy = mock(Player.class);
    var modern = mock(Player.class);
    var data = mock(BlockData.class);
    var block = mock(Block.class);
    var a = new PortalEntitySolid(new Location(world, 1, 64, 3), data, true);
    var b = new PortalEntitySolid(new Location(world, 2, 64, 3), data, true);
    when(world.getPlayers()).thenReturn(List.of(legacy, modern, alsoLegacy));
    when(world.getBlockAt(a.getLocation())).thenReturn(block);
    when(world.getBlockAt(b.getLocation())).thenReturn(block);
    when(block.getBlockData()).thenReturn(data);
    try (var utils = mockStatic(DimensionsUtils.class)) {
      utils.when(() -> DimensionsUtils.playerSupportsSprites(modern)).thenReturn(true);
      PortalEntity.destroyAll(List.of(a, b));
      verify(world).getPlayers();
      verify(block, times(2)).getBlockData();
      for (var viewer : List.of(legacy, alsoLegacy, modern)) {
        utils.verify(() -> DimensionsUtils.playerSupportsSprites(viewer));
      }
      for (var viewer : List.of(legacy, alsoLegacy)) {
        verify(viewer).sendBlockChange(a.getLocation(), data);
        verify(viewer).sendBlockChange(b.getLocation(), data);
      }
      verifyNoInteractions(modern);
    }
  }

  @Test
  void sendsRemovalPacketsToTheirMatchingAudienceAndRefreshesAcrossWorlds() {
    var world = mock(World.class);
    var otherWorld = mock(World.class);
    var base = new Location(world, 1, 65, 7);
    var other = new Location(otherWorld, 1, 65, 7);
    var legacy = mock(Player.class);
    var sprite = mock(Player.class);
    var otherViewer = mock(Player.class);
    var data = mock(BlockData.class);
    var block = mock(Block.class);
    when(world.getPlayers()).thenReturn(List.of(legacy, sprite));
    when(otherWorld.getPlayers()).thenReturn(List.of(otherViewer));
    when(world.getBlockAt(base)).thenReturn(block);
    when(otherWorld.getBlockAt(other)).thenReturn(block);
    when(block.getBlockData()).thenReturn(data);
    try (var utils = mockStatic(DimensionsUtils.class)) {
      utils.when(() -> DimensionsUtils.playerSupportsSprites(sprite)).thenReturn(true);
      var sand = new ArrayList<Player>();
      var text = new ArrayList<Player>();
      var pass = new PortalRemoval();
      pass.sprites(base, text::add);
      pass.blocks(base, true, sand::add);
      pass.sprites(other, text::add);
      pass.blocks(other, false, null);
      assertEquals(List.of(sprite), text);
      assertEquals(List.of(legacy), sand);
      verify(sprite).sendBlockChange(base, data);
      verify(legacy).sendBlockChange(base, data);
      verify(otherViewer).sendBlockChange(other, data);
      verifyNoMoreInteractions(sprite, legacy, otherViewer);
      verify(world).getPlayers();
      verify(otherWorld).getPlayers();
      verify(block, times(3)).getBlockData();
    }
  }

  @Test
  void leavesCustomOverridesInControlAndSkipsUnneededClientChecks() {
    var world = mock(World.class);
    var player = mock(Player.class);
    var block = mock(Block.class);
    var data = mock(BlockData.class);
    var location = new Location(world, 2, 64, 3);
    var custom =
        new PortalEntitySolid(location, data, false) {
          @Override
          public void destroy(Player p) {
            p.sendMessage("custom removal");
          }
        };
    var display = new PortalEntitySolid(location, data, false);
    when(world.getPlayers()).thenReturn(List.of(player));
    when(world.getBlockAt(display.getLocation())).thenReturn(block);
    when(block.getBlockData()).thenReturn(data);
    try (var utils = mockStatic(DimensionsUtils.class)) {
      PortalEntity.destroyAll(List.of(custom, display));
      verify(player).sendMessage("custom removal");
      verify(player).sendBlockChange(display.getLocation(), data);
      utils.verifyNoInteractions();
    }
  }
}
