package me.xxastaspastaxx.dimensions.addons.chargeonuse;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

public class DimensionsChargeOnUse extends DimensionsAddon implements Listener {
  private record Account(CompletePortal portal, UUID player) {}

  private record Debit(Economy provider, Player player, double amount, AtomicBoolean outstanding) {}

  private Plugin pl;
  private volatile Map<Account, Debit> pending;

  public DimensionsChargeOnUse() {
    super(
        "DimensionsChargeOnUseAddon",
        "4.0.0",
        "Charge players for using a portal",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public boolean onLoad(Dimensions main) {
    return main.getServer().getPluginManager().getPlugin("Vault") != null;
  }

  @Override
  public void onEnable(Dimensions main) {
    pl = main;
    pending = new ConcurrentHashMap<>();
    main.getServer().getPluginManager().registerEvents(this, pl);
  }

  @Override
  public void onDisable() {
    var active = pending;
    pending = null;
    if (active != null) active.forEach(this::refund);
  }

  private Economy provider() {
    try {
      return pl.getServer().getServicesManager().load(Economy.class);
    } catch (RuntimeException error) {
      pl.getLogger().log(Level.WARNING, "Cannot access the Vault economy provider", error);
      return null;
    }
  }

  private static double amount(CompletePortal portal) {
    Object value = getOption(portal, "chargeAmount");
    if (value == null) return 0;
    return value instanceof Number number ? number.doubleValue() : Double.NaN;
  }

  private static void deny(CustomPortalUseEvent event) {
    event.setCancelled(true);
    if (getOption(event.getCompletePortal(), "chargeDenyMessage") instanceof String message)
      event.getEntity().sendMessage(message);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
  public void onPortalUse(CustomPortalUseEvent event) {
    if (!(event.getEntity() instanceof Player player)) return;
    CompletePortal portal = event.getCompletePortal();
    double price = amount(portal);
    if (price == 0 || !shouldPlayerPay(portal, player)) return;
    try {
      Economy economy = provider();
      double balance = economy == null ? Double.NaN : economy.getBalance(player);
      if (Double.isFinite(balance) && Double.isFinite(price) && price > 0 && balance >= price)
        return;
    } catch (RuntimeException error) {
      pl.getLogger()
          .log(Level.WARNING, "Cannot check the portal balance for " + player.getUniqueId(), error);
    }
    deny(event);
  }

  // Debit before command and proxy MONITOR handlers so a denied withdrawal can still cancel use.
  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void postPortalUse(CustomPortalUseEvent event) {
    if (event.isCancelled() || !(event.getEntity() instanceof Player player)) return;
    CompletePortal portal = event.getCompletePortal();
    double price = amount(portal);
    if (price == 0 || !shouldPlayerPay(portal, player)) return;
    var active = pending;
    Economy economy = provider();
    if (active == null || economy == null || !Double.isFinite(price) || price <= 0) {
      deny(event);
      return;
    }
    Account account = new Account(portal, player.getUniqueId());
    boolean once = !Boolean.FALSE.equals(getOption(portal, "chargeOneTime"));
    Object message = getOption(portal, "chargeAcceptMessage");
    Debit debit = new Debit(economy, player, price, new AtomicBoolean());
    if (active.putIfAbsent(account, debit) != null) {
      deny(event);
      return;
    }

    try {
      // The previous trip could have finished between the initial check and reservation.
      if (!shouldPlayerPay(portal, player)) return;
      var response = economy.withdrawPlayer(player, price);
      debit.outstanding.set(response != null && response.transactionSuccess());
    } catch (RuntimeException error) {
      pl.getLogger()
          .log(Level.WARNING, "Cannot withdraw the portal fee for " + account.player, error);
    } finally {
      if (!debit.outstanding.get()) active.remove(account, debit);
    }

    // A reload can retire this generation while the provider is processing a withdrawal.
    if (pending != active || !debit.outstanding.get()) {
      refund(account, debit);
      deny(event);
      return;
    }
    event.onUseResult(
        success -> {
          try {
            if (!success) {
              refund(account, debit);
            } else if (debit.outstanding.compareAndSet(true, false)) {
              if (once) portal.setTag("PAID_" + account.player, true);
              if (message instanceof String text) {
                if (Bukkit.isOwnedByCurrentRegion(player)) player.sendMessage(text);
                else
                  DimensionsScheduler.runEntityDelayed(
                      player, pl, () -> player.sendMessage(text), null, 1);
              }
            }
          } finally {
            active.remove(account, debit);
          }
        });
  }

  private void refund(Account account, Debit debit) {
    if (!debit.outstanding.compareAndSet(true, false)) return;
    String warning = "Cannot refund portal fee of " + debit.amount + " to " + account.player;
    try {
      var result = debit.provider.depositPlayer(debit.player, debit.amount);
      if (result == null || !result.transactionSuccess()) pl.getLogger().warning(warning);
    } catch (RuntimeException error) {
      pl.getLogger().log(Level.WARNING, warning, error);
    }
  }

  public boolean shouldPlayerPay(CompletePortal complete, Player p) {
    if (!Boolean.TRUE.equals(getOption(complete, "chargeOnReturn"))
        && complete.getWorld().equals(complete.getCustomPortal().getWorld())) return false;
    return Boolean.FALSE.equals(getOption(complete, "chargeOneTime"))
        || !Boolean.TRUE.equals(complete.getTag("PAID_" + p.getUniqueId()));
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    Object raw = portalConfig.get("Addon.ChargeOnUse.Amount", 0);
    if (!(raw instanceof Number number)
        || !Double.isFinite(number.doubleValue())
        || number.doubleValue() < 0)
      throw new IllegalArgumentException(
          "Addon.ChargeOnUse.Amount must be a finite, non-negative number");
    double price = number.doubleValue();
    setOption(portal, "chargeAmount", price == 0 ? null : price);
    if (price == 0) return;
    setOption(
        portal,
        "chargeOnReturn",
        PortalConfiguration.flag(portalConfig, "Addon.ChargeOnUse.ChargeOnReturn", false));
    setOption(
        portal,
        "chargeOneTime",
        PortalConfiguration.flag(portalConfig, "Addon.ChargeOnUse.OneTimePayment", true));
    setOption(
        portal,
        "chargeDenyMessage",
        portalConfig
            .getString(
                "Addon.ChargeOnUse.DenyMessage", "You do not have enough money to use this portal.")
            .replace("&", "§"));
    setOption(
        portal,
        "chargeAcceptMessage",
        portalConfig
            .getString(
                "Addon.ChargeOnUse.ChargeMessage", "You have been charged for using this portal.")
            .replace("&", "§"));
  }
}
