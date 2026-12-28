package me.xxastaspastaxx.dimensions.addons.chargeonuse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.EconomyResponse.ResponseType;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ChargeOnUseTest {
  private final Dimensions plugin = mock(Dimensions.class);
  private final Logger logger = mock(Logger.class);
  private final ServicesManager services = mock(ServicesManager.class);
  private final Economy economy = mock(Economy.class);
  private final DimensionsChargeOnUse addon = new DimensionsChargeOnUse();
  private final Player player = mock(Player.class);
  private final CustomPortal type = mock(CustomPortal.class);
  private final World origin = mock(World.class);
  private final CompletePortal portal = new CompletePortal(type, origin, null);
  private final YamlConfiguration config = new YamlConfiguration();
  private final UUID id = UUID.randomUUID();
  private final EconomyResponse success = new EconomyResponse(8, 42, ResponseType.SUCCESS, null);
  private final EconomyResponse denied = new EconomyResponse(0, 4, ResponseType.FAILURE, "denied");
  private final List<Consumer<Boolean>> results = new ArrayList<>();
  private MockedStatic<Bukkit> bukkit;

  @BeforeEach
  void setUp() {
    bukkit = mockStatic(Bukkit.class);
    var server = mock(Server.class);
    var manager = mock(PluginManager.class);
    bukkit.when(Bukkit::getPluginManager).thenReturn(manager);
    bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
    when(server.getPluginManager()).thenReturn(manager);
    when(server.getServicesManager()).thenReturn(services);
    when(plugin.getServer()).thenReturn(server);
    when(plugin.getLogger()).thenReturn(logger);
    when(player.getUniqueId()).thenReturn(id);
    when(type.getWorld()).thenReturn(mock(World.class));
    addon.onEnable(plugin);
    when(services.load(Economy.class)).thenReturn(economy);
    when(economy.getBalance(player)).thenReturn(50.0);
    when(economy.withdrawPlayer(player, 8)).thenReturn(success);
    when(economy.depositPlayer(player, 8)).thenReturn(success);
    config.set("Addon.ChargeOnUse.Amount", 8);
    config.set("Addon.ChargeOnUse.DenyMessage", "&cDenied");
    config.set("Addon.ChargeOnUse.ChargeMessage", "&aPaid");
    addon.registerPortal(config, type);
  }

  @AfterEach
  void tearDown() {
    bukkit.close();
    DimensionsAddon.resetOptions();
  }

  private CustomPortalUseEvent attempt() {
    var event = new CustomPortalUseEvent(portal, player, null, results);
    addon.onPortalUse(event);
    if (!event.isCancelled()) addon.postPortalUse(event);
    return event;
  }

  @Test
  void quotedPaymentFlagsDoNotSilentlyExemptRepeatOrReturnTrips() {
    config.set("Addon.ChargeOnUse.ChargeOnReturn", " TRUE ");
    config.set("Addon.ChargeOnUse.OneTimePayment", "false");
    addon.registerPortal(config, type);
    assertEquals(true, DimensionsAddon.getOption(type, "chargeOnReturn"));
    assertEquals(false, DimensionsAddon.getOption(type, "chargeOneTime"));
    config.set("Addon.ChargeOnUse.OneTimePayment", "sometimes");
    assertThrows(IllegalArgumentException.class, () -> addon.registerPortal(config, type));
  }

  @Test
  void providerCanAppearOrDisappearBetweenUses() {
    when(services.load(Economy.class)).thenReturn(null, economy);
    assertTrue(attempt().isCancelled());
    verify(player).sendMessage("§cDenied");
    assertFalse(attempt().isCancelled());
    verify(economy).withdrawPlayer(player, 8);
    assertTrue(portal.getTags().isEmpty());
    verify(player, never()).sendMessage("§aPaid");
    results.getFirst().accept(true);
    assertEquals(true, portal.getTag("PAID_" + id));
    verify(player).sendMessage("§aPaid");
    assertFalse(attempt().isCancelled());
    verify(economy).withdrawPlayer(player, 8);
  }

  @Test
  void lowInvalidOrUnavailableBalanceCannotAuthorizePayment() {
    when(economy.getBalance(player))
        .thenReturn(7.0, Double.NaN, Double.POSITIVE_INFINITY)
        .thenThrow(new IllegalStateException("offline"));
    for (int i = 0; i < 4; i++) assertTrue(attempt().isCancelled());
    verify(economy, never()).withdrawPlayer(player, 8);
    assertTrue(portal.getTags().isEmpty());
  }

  @Test
  void failedWithdrawalsNeverClaimPaymentOrBlockRetry() {
    when(economy.withdrawPlayer(player, 8))
        .thenReturn(denied)
        .thenReturn(null)
        .thenThrow(new IllegalStateException("offline"))
        .thenReturn(success);
    for (int i = 0; i < 3; i++) assertTrue(attempt().isCancelled());
    assertTrue(results.isEmpty());
    assertTrue(portal.getTags().isEmpty());
    verify(player, never()).sendMessage("§aPaid");
    assertFalse(attempt().isCancelled());
    results.getFirst().accept(true);
    assertFalse(addon.shouldPlayerPay(portal, player));
  }

  @Test
  void overlappingUseCannotWithdrawTwiceAndFailureRefundsOriginalProviderOnce() {
    assertFalse(attempt().isCancelled());
    assertTrue(attempt().isCancelled());
    verify(economy).withdrawPlayer(player, 8);
    var other = mock(Economy.class);
    when(services.load(Economy.class)).thenReturn(other);
    results.getFirst().accept(false);
    results.getFirst().accept(false);
    verify(economy).depositPlayer(player, 8);
    verifyNoInteractions(other);
    verify(player, never()).sendMessage("§aPaid");
    assertTrue(portal.getTags().isEmpty());
    when(services.load(Economy.class)).thenReturn(economy);
    assertFalse(attempt().isCancelled());
    results.getLast().accept(true);
    assertFalse(addon.shouldPlayerPay(portal, player));
  }

  @Test
  void disableReturnsOutstandingDebitsAndLateResultsCannotMarkThemPaid() {
    attempt();
    addon.onDisable();
    results.getFirst().accept(true);
    verify(economy).depositPlayer(player, 8);
    assertTrue(portal.getTags().isEmpty());
    verify(player, never()).sendMessage("§aPaid");
  }

  @Test
  void failedRefundIsLoggedWithTheAccountAndDoesNotStrandTheReservation() {
    when(economy.depositPlayer(player, 8))
        .thenReturn(denied)
        .thenThrow(new IllegalStateException("offline"));
    for (int i = 0; i < 2; i++) {
      assertFalse(attempt().isCancelled());
      results.getLast().accept(false);
    }
    verify(logger).warning(contains(id.toString()));
    verify(logger)
        .log(eq(Level.WARNING), contains(id.toString()), isA(IllegalStateException.class));
    assertTrue(portal.getTags().isEmpty());
  }

  @Test
  void repeatChargesAndReturnExemptionsDoNotCreatePersistedPlayerEntries() {
    when(type.getWorld()).thenReturn(origin);
    assertFalse(attempt().isCancelled());
    verifyNoInteractions(economy);
    config.set("Addon.ChargeOnUse.ChargeOnReturn", true);
    config.set("Addon.ChargeOnUse.OneTimePayment", false);
    addon.registerPortal(config, type);
    for (int i = 0; i < 2; i++) {
      assertFalse(attempt().isCancelled());
      results.getLast().accept(true);
    }
    verify(economy, times(2)).withdrawPlayer(player, 8);
    assertTrue(portal.getTags().isEmpty());
  }

  @Test
  void aProviderRemovedDuringDispatchCancelsBeforeCommandsCanRun() throws Exception {
    var handler =
        DimensionsChargeOnUse.class
            .getMethod("postPortalUse", CustomPortalUseEvent.class)
            .getAnnotation(org.bukkit.event.EventHandler.class);
    assertEquals(org.bukkit.event.EventPriority.HIGHEST, handler.priority());
    assertTrue(handler.ignoreCancelled());
    when(services.load(Economy.class)).thenReturn(economy).thenReturn(null);
    assertTrue(attempt().isCancelled());
    verify(economy, never()).withdrawPlayer(player, 8);
  }

  @Test
  void disablingDuringWithdrawalRefundsAndCancelsTheUse() {
    when(economy.withdrawPlayer(player, 8))
        .thenAnswer(
            invocation -> {
              addon.onDisable();
              return success;
            });
    assertTrue(attempt().isCancelled());
    verify(economy).depositPlayer(player, 8);
    assertTrue(results.isEmpty());
  }

  @Test
  void aLateCancellationRefundsButAnAcceptedProxyHandoffCounts() {
    var failed = attempt();
    failed.disableTeleport();
    failed.setCancelled(true);
    results.getFirst().accept(false);
    var handled = attempt();
    handled.disableTeleport();
    results.getLast().accept(false);
    verify(economy, times(2)).withdrawPlayer(player, 8);
    verify(economy).depositPlayer(player, 8);
    verify(player).sendMessage("§aPaid");
    assertFalse(addon.shouldPlayerPay(portal, player));
  }

  @Test
  void freePortalsSkipTheProvider() {
    config.set("Addon.ChargeOnUse.Amount", 0);
    addon.registerPortal(config, type);
    assertFalse(attempt().isCancelled());
    verifyNoInteractions(economy);
    assertTrue(portal.getTags().isEmpty());
  }

  @Test
  void invalidConfigurationNeverBecomesACreditOrFreeEntry() {
    for (Object amount : List.of(-1, Double.NaN, Double.POSITIVE_INFINITY, "oops")) {
      config.set("Addon.ChargeOnUse.Amount", amount);
      assertThrows(IllegalArgumentException.class, () -> addon.registerPortal(config, type));
    }
  }
}
