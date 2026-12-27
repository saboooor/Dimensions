package me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock;

import static org.mockito.Mockito.*;

import com.bgsoftware.superiorskyblock.api.events.IslandChunkResetEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandCreateEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandDisbandEvent;
import com.bgsoftware.superiorskyblock.api.events.PostIslandCreateEvent;
import com.bgsoftware.superiorskyblock.api.island.Island;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.pastedportals.DimensionsPastedPortalsAddon;
import me.xxastaspastaxx.dimensions.addons.pastedportals.PortalSignScanner;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SuperiorSkyblockTest {
  private final World world = mock(World.class);
  private final Island island = mock(Island.class);
  private final Dimensions plugin = mock(Dimensions.class);
  private final IslandChunkResetEvent reset = mock(IslandChunkResetEvent.class);
  private PastedSuperiorSkyblock listener;

  @BeforeEach
  void setup() {
    var addon = mock(DimensionsPastedPortalsAddon.class);
    when(addon.getPlugin()).thenReturn(plugin);
    when(island.getMinimum()).thenReturn(new Location(world, -30, 0, -15));
    when(island.getMaximum()).thenReturn(new Location(world, 30, 0, 15));
    when(reset.getIsland()).thenReturn(island);
    when(reset.getWorld()).thenReturn(world);
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getPluginManager).thenReturn(mock(PluginManager.class));
      listener = new PastedSuperiorSkyblock(addon);
    }
  }

  @Test
  void creationWaitsForTheFinishedSchematicAndBatchesEveryChunk() {
    var creating = mock(IslandCreateEvent.class);
    var ready = mock(PostIslandCreateEvent.class);
    when(creating.getIsland()).thenReturn(island);
    when(ready.getIsland()).thenReturn(island);
    try (var scanner = mockStatic(PortalSignScanner.class)) {
      listener.onIslandCreated(creating);
      listener.onIslandRegen(reset);
      when(reset.getChunkX()).thenReturn(1);
      listener.onIslandRegen(reset);
      scanner.verifyNoInteractions();
      listener.onIslandReady(ready);
      scanner.verify(() -> PortalSignScanner.scanArea(plugin, world, -30, -15, 30, 15));
      listener.onIslandRegen(reset);
      scanner.verify(() -> PortalSignScanner.scanChunk(eq(plugin), eq(world), eq(1), eq(0), any()));
      scanner.verifyNoMoreInteractions();
      verifyNoInteractions(world);
    }
  }

  @Test
  void standaloneResetAndDisbandNeedNoPriorCreationEvent() {
    var disband = mock(IslandDisbandEvent.class);
    when(disband.getIsland()).thenReturn(island);
    try (var scanner = mockStatic(PortalSignScanner.class);
        var portals = mockStatic(IslandPortals.class)) {
      listener.onIslandRegen(reset);
      scanner.verify(() -> PortalSignScanner.scanChunk(eq(plugin), eq(world), eq(0), eq(0), any()));
      listener.onIslandDeleted(disband);
      portals.verify(() -> IslandPortals.remove(eq(world), any()));
      listener.onIslandRegen(reset);
      listener.onIslandRegen(reset);
      scanner.verifyNoMoreInteractions();
      verifyNoInteractions(world);
    }
  }
}
