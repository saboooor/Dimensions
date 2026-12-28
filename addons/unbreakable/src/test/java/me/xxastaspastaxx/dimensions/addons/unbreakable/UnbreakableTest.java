package me.xxastaspastaxx.dimensions.addons.unbreakable;

import static me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import java.util.EnumSet;
import java.util.List;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class UnbreakableTest {
  private final DimensionsUnbreakable addon = new DimensionsUnbreakable();
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal = new CompletePortal(type, mock(World.class), null);

  private void configure(String yaml) throws Exception {
    var config = new YamlConfiguration();
    config.loadFromString("Addon:\n  Unbreakable: " + yaml);
    addon.registerPortal(config, type);
  }

  private boolean protectedFrom(CustomPortalDestroyCause cause) {
    var event = new CustomPortalBreakEvent(portal, cause, null);
    addon.destroyPortal(event);
    return event.isCancelled();
  }

  @AfterEach
  void reset() {
    DimensionsAddon.resetOptions();
  }

  @Test
  void documentedExplosionExampleCoversBothSources() throws Exception {
    configure("[PLAYER, EXPLOSION]");
    assertTrue(protectedFrom(ENTITY));
    assertTrue(protectedFrom(BLOCK_PHYSICS));
    assertTrue(protectedFrom(PLAYER));
    assertFalse(protectedFrom(PLAYER_INSIDE));
    assertFalse(protectedFrom(PLUGIN));
  }

  @Test
  void acceptsSingleCauseAndClearsRemovedRules() throws Exception {
    configure("' player_inside '");
    assertTrue(protectedFrom(PLAYER_INSIDE));
    assertFalse(protectedFrom(PLAYER));
    configure("[ piston, ENTITY, ENTITY ]");
    assertTrue(protectedFrom(PISTON));
    assertFalse(protectedFrom(PLAYER_INSIDE));
    assertFalse(protectedFrom(BLOCK_PHYSICS));
    configure("[]");
    assertFalse(protectedFrom(PISTON));
    configure("PLAYER");
    addon.registerPortal(new YamlConfiguration(), type);
    assertFalse(protectedFrom(PLAYER));
  }

  @Test
  void respectsImmutableAndSetOverrides() throws Exception {
    configure("[PLAYER]");
    DimensionsAddon.setOption(portal, "unbreakableList", List.of(PISTON));
    assertTrue(protectedFrom(PISTON));
    assertFalse(protectedFrom(PLAYER));
    DimensionsAddon.setOption(portal, "unbreakableList", EnumSet.of(REDSTONE));
    assertTrue(protectedFrom(REDSTONE));
    DimensionsAddon.setOption(portal, "unbreakableList", null);
    assertTrue(protectedFrom(PLAYER));
  }

  @Test
  void invalidRulesDoNotInstallPartialProtection() throws Exception {
    configure("[PLUGIN]");
    for (String value : List.of("[ENTITY, INVALID]", "[ENTITY, null]", "true", "{PLAYER: false}")) {
      var failure = assertThrows(IllegalArgumentException.class, () -> configure(value));
      assertTrue(failure.getMessage().contains("Addon.Unbreakable"));
      assertTrue(protectedFrom(PLUGIN));
      assertFalse(protectedFrom(ENTITY));
    }
  }
}
