package me.xxastaspastaxx.dimensions.addons.forcelink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortalManager;
import me.xxastaspastaxx.dimensions.completePortal.PortalLinks;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalDestroyCause;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ForceLinkTest {
  private final DimensionsForceLink addon = new DimensionsForceLink();
  private final LinkPortalsCommand command =
      new LinkPortalsCommand("forceLink", "", new String[0], "", "", true, addon);
  private final Player player = mock(Player.class);
  private final UUID id = UUID.randomUUID();
  private final CompletePortal first = new CompletePortal(null, null, null);
  private final CompletePortal second = new CompletePortal(null, null, null);
  private final CompletePortalManager manager = mock(CompletePortalManager.class);
  private final Location target = mock(Location.class);
  private MockedStatic<Dimensions> dimensions;

  @BeforeEach
  void setUp() {
    dimensions = mockStatic(Dimensions.class);
    dimensions.when(Dimensions::getCompletePortalManager).thenReturn(manager);
    when(player.getUniqueId()).thenReturn(id);
    var block = mock(Block.class);
    when(block.getLocation()).thenReturn(target);
    when(player.getLineOfSight(null, 5)).thenReturn(List.of(block));
    when(manager.isRegistered(first)).thenReturn(true);
    look(first);
  }

  @AfterEach
  void close() {
    dimensions.close();
    DimensionsAddon.resetOptions();
  }

  private void look(CompletePortal portal) {
    when(manager.getCompletePortal(target, false, false)).thenReturn(portal);
  }

  private void execute(String action) {
    command.execute(player, new String[] {"forceLink", action});
  }

  @Test
  void typosAndSelfLinksDoNotConsumeTheSelection() {
    execute("select");
    execute("set");
    assertNull(first.getLinkedPortal());
    look(second);
    execute("st");
    assertSame(first, addon.selections.get(id));
    assertNull(second.getLinkedPortal());
    var oldPartner = new CompletePortal(null, null, null);
    PortalLinks.connect(first, oldPartner);
    execute("SET");
    verify(manager, never()).getCompletePortals();
    assertSame(second, first.getLinkedPortal());
    assertSame(first, second.getLinkedPortal());
    assertNull(oldPartner.getLinkedPortal());
    assertTrue(addon.selections.isEmpty());
  }

  @Test
  void aSelectionFromAnOldManagerCannotBeLinked() {
    execute("select");
    look(second);
    when(manager.isRegistered(first)).thenReturn(false);
    execute("set");
    assertNull(first.getLinkedPortal());
    assertNull(second.getLinkedPortal());
    assertTrue(addon.selections.isEmpty());
  }

  @Test
  void worldUnloadClearsOnlyTheRetiredSelection() {
    var other = UUID.randomUUID();
    addon.selections.put(other, second);
    execute("select");
    addon.onPortalUnload(first, second);
    assertNull(addon.selections.get(id));
    assertSame(second, addon.selections.get(other));
  }

  @Test
  void cancellationOnlyClearsThisPlayersSelectionWithoutLookingAtABlock() {
    var other = UUID.randomUUID();
    addon.selections.put(other, second);
    PortalLinks.connect(first, second);
    execute("select");
    clearInvocations(player);
    command.execute(player, new String[] {"forceLink", "cancel", "extra"});
    assertSame(first, addon.selections.get(id));
    execute("CANCEL");
    execute("cancel");
    assertNull(addon.selections.get(id));
    assertSame(second, addon.selections.get(other));
    verify(player, never()).getLineOfSight(any(), anyInt());
    assertSame(second, first.getLinkedPortal());
    assertSame(first, second.getLinkedPortal());
  }

  @Test
  void completionsFilterActionNamesAndRejectExtraArguments() {
    assertEquals(
        List.of("cancel"), command.onTabComplete(player, new String[] {"forceLink", "CA"}));
    assertEquals(
        List.of("select", "set"), command.onTabComplete(player, new String[] {"forceLink", "se"}));
    assertTrue(command.onTabComplete(player, new String[] {"forceLink", "set", ""}).isEmpty());
  }

  @Test
  void unlinkClearsReciprocalLinksWithoutConsumingTheSelection() {
    execute("select");
    PortalLinks.connect(first, second);
    look(second);
    execute("UNLINK");
    assertNull(first.getLinkedPortal());
    assertNull(second.getLinkedPortal());
    assertSame(first, addon.selections.get(id));
    execute("unlink");
    verify(manager, never()).removePortal(any(), any(), any());
    assertEquals(
        List.of("unlink"), command.onTabComplete(player, new String[] {"forceLink", "un"}));
  }

  @Test
  void oneWayUnlinkLeavesAnUnrelatedPairIntact() {
    var third = new CompletePortal(null, null, null);
    PortalLinks.connect(second, third);
    first.setLinkedPortal(second);
    execute("unlink");
    assertNull(first.getLinkedPortal());
    assertSame(third, second.getLinkedPortal());
    assertSame(second, third.getLinkedPortal());
  }

  @Test
  void neitherActionCanDetachAProxyOrAViewOwnedByBetterPortals() {
    first.setLinkedPortal(first);
    execute("unlink");
    assertSame(first, first.getLinkedPortal());
    first.unlinkPortal();
    execute("select");
    look(second);
    second.setTag("bungeeLink", "other-server");
    execute("set");
    assertNull(second.getLinkedPortal());
    second.setTag("bungeeLink", null);
    var third = new CompletePortal(null, null, null);
    PortalLinks.connect(second, third);
    third.setTag("betterPortal", true);
    execute("unlink");
    execute("set");
    assertSame(first, addon.selections.get(id));
    assertSame(third, second.getLinkedPortal());
    third.setTag("betterPortal", null);
    DimensionsAddon.setOption(second, "betterPortal", true);
    DimensionsAddon.setOption(third, "betterPortal", true);
    execute("unlink");
    assertSame(third, second.getLinkedPortal());
  }

  @Test
  void disconnectBreakAndDisableDiscardSelections() {
    execute("select");
    var quit = mock(PlayerQuitEvent.class);
    when(quit.getPlayer()).thenReturn(player);
    addon.quit(quit);
    assertTrue(addon.selections.isEmpty());
    execute("select");
    addon.broken(new CustomPortalBreakEvent(second, CustomPortalDestroyCause.PLUGIN, null));
    assertSame(first, addon.selections.get(id));
    addon.broken(new CustomPortalBreakEvent(first, CustomPortalDestroyCause.PLUGIN, null));
    assertTrue(addon.selections.isEmpty());
    execute("select");
    addon.onDisable();
    assertTrue(addon.selections.isEmpty());
  }
}
