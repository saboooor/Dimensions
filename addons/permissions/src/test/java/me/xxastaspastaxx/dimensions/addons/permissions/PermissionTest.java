package me.xxastaspastaxx.dimensions.addons.permissions;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PermissionTest {
  private final DimensionsPermissions addon = new DimensionsPermissions();
  private final CustomPortal type = mock(CustomPortal.class);
  private final CompletePortal portal = new CompletePortal(type, null, null);
  private final Player player = mock(Player.class);
  private final CustomPortalUseEvent use = new CustomPortalUseEvent(portal, player, null);
  private final CustomPortalIgniteEvent ignite =
      new CustomPortalIgniteEvent(portal, CustomPortalIgniteCause.PLAYER, player, null);

  private void configure(String node) {
    var config = new YamlConfiguration();
    config.set("Addon.Permission.Node", node);
    config.set("Addon.Permission.DenyMessage", "&cMembers only");
    addon.registerPortal(config, type);
  }

  @AfterEach
  void reset() {
    DimensionsAddon.resetOptions();
  }

  @Test
  void permissionAppliesEquallyToIgnitionAndTravel() {
    configure("dim.members");
    addon.onPortalUse(use);
    addon.onPortalIgnite(ignite);
    assertTrue(use.isCancelled());
    assertTrue(ignite.isCancelled());
    verify(player, times(2)).sendMessage("§cMembers only");
  }

  @Test
  void trimsTheConfiguredPermissionBeforeCheckingIt() {
    configure(" dim.members ");
    when(player.hasPermission("dim.members")).thenReturn(true);
    addon.onPortalUse(use);
    addon.onPortalIgnite(ignite);
    assertFalse(use.isCancelled());
    assertFalse(ignite.isCancelled());
  }

  @Test
  void removingTheRuleClearsPreviousOptions() {
    for (String disabled : new String[] {"none", " NONE ", null}) {
      configure("dim.members");
      configure(disabled);
      assertNull(DimensionsAddon.getOption(type, "permissionNode"));
      assertNull(DimensionsAddon.getOption(type, "permissionDenyMessage"));
      addon.onPortalUse(use);
      assertFalse(use.isCancelled());
    }
    verifyNoInteractions(player);
  }

  @Test
  void aMissingOrBrokenMessageCannotBypassTheCheck() {
    configure("dim.members");
    DimensionsAddon.setOption(portal, "permissionDenyMessage", "NULL");
    addon.onPortalUse(use);
    assertTrue(use.isCancelled());
    DimensionsAddon.setOption(portal, "permissionDenyMessage", 41);
    addon.onPortalIgnite(ignite);
    assertTrue(ignite.isCancelled());
    verify(player, never()).sendMessage(nullable(String.class));
  }

  @Test
  void permissionDoesNotBlockRestoringSavedPortals() {
    configure("dim.members");
    var loaded =
        new CustomPortalIgniteEvent(portal, CustomPortalIgniteCause.LOAD_PORTAL, null, null);
    addon.onPortalIgnite(loaded);
    assertFalse(loaded.isCancelled());
  }

  @Test
  void anEmptyNodeCannotSilentlyOpenARestrictedPortal() {
    configure("dim.members");
    assertThrows(IllegalArgumentException.class, () -> configure("   "));
    addon.onPortalUse(use);
    assertTrue(use.isCancelled());
  }

  @Test
  void silentDenialsAndPerEntranceOverridesStillRequirePermission() {
    configure("dim.members");
    when(player.hasPermission("dim.members")).thenReturn(true);
    DimensionsAddon.setOption(portal, "permissionNode", "dim.staff");
    DimensionsAddon.setOption(portal, "permissionDenyMessage", "");
    addon.onPortalUse(use);
    assertTrue(use.isCancelled());
    verify(player).hasPermission("dim.staff");
    verify(player, never()).sendMessage(nullable(String.class));
  }
}
