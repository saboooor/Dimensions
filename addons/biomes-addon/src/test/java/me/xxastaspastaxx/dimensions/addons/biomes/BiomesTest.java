package me.xxastaspastaxx.dimensions.addons.biomes;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BiomesTest {
  private final DimensionsBiomes addon =
      new DimensionsBiomes(
          Map.of(
                  NamespacedKey.minecraft("forest"),
                  Biome.FOREST,
                  NamespacedKey.minecraft("plains"),
                  Biome.PLAINS,
                  NamespacedKey.minecraft("desert"),
                  Biome.DESERT)
              ::get);
  private final CompletePortal portal = mock(CompletePortal.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final Player player = mock(Player.class);
  private final Block block = mock(Block.class);

  @BeforeEach
  void setup() {
    var location = mock(Location.class);
    when(portal.getCustomPortal()).thenReturn(type);
    when(portal.getCenter()).thenReturn(location);
    when(location.getBlock()).thenReturn(block);
  }

  @AfterEach
  void reset() {
    DimensionsAddon.resetOptions();
  }

  private void configure(Object spec) {
    var config = new YamlConfiguration();
    config.set("Addon.Biomes.Allowed", spec);
    config.set("Addon.Biomes.DenyMessage", "&cClosed");
    addon.registerPortal(config, type);
  }

  private boolean allowed(Biome biome) {
    when(block.getBiome()).thenReturn(biome);
    var use = new CustomPortalUseEvent(portal, player, null);
    var ignite = new CustomPortalIgniteEvent(portal, CustomPortalIgniteCause.PLAYER, player, null);
    addon.onPortalUse(use);
    addon.onPortalIgnite(ignite);
    assertEquals(ignite.isCancelled(), use.isCancelled());
    return !use.isCancelled();
  }

  @Test
  void commasWhitespaceAndYamlListsAllHonorAllowedNames() {
    for (Object spec :
        List.of("forest,plains", "  FOREST,  Minecraft:Plains ", List.of("forest", "Plains"))) {
      configure(spec);
      assertTrue(allowed(Biome.PLAINS));
      assertTrue(allowed(Biome.FOREST));
      assertFalse(allowed(Biome.DESERT));
    }
    verify(player, times(6)).sendMessage("§cClosed");
  }

  @Test
  void exclusionsOverrideExplicitNamesAndAllDoesNotRequireEnumeratingEveryBiome() {
    configure("all,!desert");
    assertFalse(allowed(Biome.DESERT));
    assertTrue(allowed(Biome.OCEAN));
    configure(List.of("forest", "plains", "!plains"));
    assertFalse(allowed(Biome.PLAINS));
    assertFalse(allowed(Biome.DESERT));
    assertTrue(allowed(Biome.FOREST));
    configure("!forest");
    assertTrue(allowed(Biome.OCEAN));
    assertFalse(allowed(Biome.FOREST));
  }

  @Test
  void invalidNamesCannotSilentlyTurnARestrictionIntoAllowAll() {
    for (Object spec :
        List.of("nowhere", "forest, typo", "all, !", "forest,", "custom:forest", List.of(23)))
      assertThrows(IllegalArgumentException.class, () -> configure(spec));
  }

  @Test
  void unrestrictedPortalsSkipBiomeLookupsAfterReconfiguration() {
    configure("forest");
    configure("ALL");
    assertTrue(allowed(Biome.DESERT));
    verify(portal, never()).getCenter();
  }

  @Test
  void perEntranceOverridesNeedNotBeArrayLists() {
    configure("forest");
    DimensionsAddon.setOption(portal, "biomesEnabled", List.of(Biome.PLAINS));
    assertTrue(allowed(Biome.PLAINS));
    assertFalse(allowed(Biome.FOREST));
  }
}
