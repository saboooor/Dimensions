package me.xxastaspastaxx.dimensions.addons.customlighter;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.lone.itemsadder.api.CustomStack;
import java.util.List;
import me.xxastaspastaxx.dimensions.addons.customlighter.itemmanager.*;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

class CustomLighterItemTest {
  private final ItemStack required = mock(ItemStack.class);
  private final ItemStack offered = mock(ItemStack.class);

  @Test
  void vanillaItemsRequireMatchingMetadataRatherThanAlphabeticalOrder() {
    var expected = mock(ItemMeta.class);
    var other = mock(ItemMeta.class);
    when(required.getItemMeta()).thenReturn(expected);
    when(offered.getItemMeta()).thenReturn(other);
    when(expected.serialize()).thenReturn(java.util.Map.of("display-name", "Alpha"));
    when(other.serialize()).thenReturn(java.util.Map.of("display-name", "Zulu"));
    var matcher = new VanillaItemManager(required);
    assertFalse(matcher.isAccepted(offered));
    when(required.isSimilar(offered)).thenReturn(true);
    assertTrue(matcher.isAccepted(offered));
    assertFalse(matcher.isAccepted(null));
  }

  @Test
  void normalWearDoesNotDisableReusableLightersOrChangeTheHeldStack() {
    var copy = mock(ItemStack.class);
    var expected = mock(Damageable.class);
    var actual = mock(Damageable.class);
    when(required.getType()).thenReturn(Material.FLINT_AND_STEEL);
    when(offered.getType()).thenReturn(Material.FLINT_AND_STEEL);
    when(required.getItemMeta()).thenReturn(expected);
    when(offered.getItemMeta()).thenReturn(actual);
    when(actual.getDamage()).thenReturn(9);
    when(offered.clone()).thenReturn(copy);
    when(copy.setItemMeta(actual)).thenReturn(true);
    when(required.isSimilar(copy)).thenReturn(true);
    assertTrue(new VanillaItemManager(required).isAccepted(offered));
    verify(actual).setDamage(0);
    verify(offered, never()).setItemMeta(any());
  }

  @Test
  void ordinaryItemsOutsideAnOptionalProviderAreNotMatches() {
    try (var items = mockStatic(CustomStack.class)) {
      var configured = mock(CustomStack.class);
      var instance = mock(CustomStack.class);
      items.when(() -> CustomStack.getInstance("a:b")).thenReturn(configured);
      var matcher = new ItemsAdderItemManager("a:b");
      assertFalse(matcher.isAccepted(offered));
      items.when(() -> CustomStack.byItemStack(offered)).thenReturn(instance);
      when(configured.matchNamespacedID(instance)).thenReturn(true);
      assertTrue(matcher.isAccepted(offered));
    }
  }

  @Test
  void aMissingOraxenRuntimeOnlyRejectsTheAffectedDefinition() {
    // Oraxen is on the compile classpath but there is no initialized Oraxen plugin here.
    var config = new YamlConfiguration();
    config.set("Addon.CustomLighter.Item", List.of("ORAXEN:torch"));
    var addon = new DimensionsCustomLighter();
    assertThrows(
        IllegalArgumentException.class,
        () -> addon.registerPortal(config, mock(CustomPortal.class)));
    assertDoesNotThrow(
        () -> addon.registerPortal(new YamlConfiguration(), mock(CustomPortal.class)));
  }

  @Test
  void malformedItemsCannotProduceAnUnrestrictedPortal() {
    var addon = new DimensionsCustomLighter();
    for (String value : List.of("missing", "THIRD:abc", "MINECRAFT:foo: bar", "MINECRAFT:")) {
      var config = new YamlConfiguration();
      config.set("Addon.CustomLighter.Item", List.of(value));
      assertThrows(
          IllegalArgumentException.class,
          () -> addon.registerPortal(config, mock(CustomPortal.class)));
    }
  }

  @Test
  void aFailingProviderCannotAuthorizeTheWrongLighter() {
    var addon = new DimensionsCustomLighter();
    var portal = mock(CompletePortal.class);
    var bad = mock(ItemManager.class);
    when(bad.isAccepted(offered)).thenThrow(new NoClassDefFoundError("missing"));
    DimensionsCustomLighter.setOption(portal, "customItem", List.of(bad));
    var attempt =
        new CustomPortalIgniteEvent(portal, CustomPortalIgniteCause.PLAYER, null, offered);
    try (var bukkit = mockStatic(org.bukkit.Bukkit.class)) {
      bukkit.when(org.bukkit.Bukkit::getLogger).thenReturn(mock(java.util.logging.Logger.class));
      addon.onPortalIgnite(attempt);
      assertTrue(attempt.isCancelled());
    }
  }
}
