package me.xxastaspastaxx.dimensions.builder;

import io.papermc.paper.event.player.AsyncChatEvent;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class CreatePortalListener implements Listener {
  private final CreatePortalManager manager;

  public CreatePortalListener(CreatePortalManager manager) {
    this.manager = manager;
  }

  @EventHandler(ignoreCancelled = true)
  public void onItemClick(InventoryClickEvent e) {
    if (!(e.getWhoClicked() instanceof Player player)) return;
    var session = manager.getInstance(player);
    var top = e.getInventory();
    if (session == null || !session.owns(top)) return;

    int slot = e.getRawSlot();
    if (slot < 0 || slot >= top.getSize()) {
      if (e.isShiftClick() || e.getAction() == InventoryAction.COLLECT_TO_CURSOR)
        e.setCancelled(true);
      return;
    }
    e.setCancelled(true);
    if (e.getCurrentItem() == null) return;

    // Actions may replace or close the inventory. Let the current click finish first.
    boolean right = e.isRightClick();
    boolean shift = e.isShiftClick();
    DimensionsScheduler.runEntityDelayed(
        player,
        Dimensions.getInstance(),
        () -> {
          if (manager.getInstance(player) == session
              && session.owns(top)
              && top.equals(player.getOpenInventory().getTopInventory())) {
            session.click(top, slot, right, shift);
          }
        },
        null,
        1);
  }

  @EventHandler(ignoreCancelled = true)
  public void onDrag(InventoryDragEvent e) {
    if (!(e.getWhoClicked() instanceof Player player)) return;
    var session = manager.getInstance(player);
    var top = e.getInventory();
    if (session != null
        && session.owns(top)
        && e.getRawSlots().stream().anyMatch(slot -> slot >= 0 && slot < top.getSize()))
      e.setCancelled(true);
  }

  @EventHandler
  public void onClose(InventoryCloseEvent e) {
    if (!(e.getPlayer() instanceof Player player)) return;
    var session = manager.getInstance(player);
    if (session != null && session.owns(e.getInventory())) manager.forget(player, session);
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent e) {
    var session = manager.getInstance(e.getPlayer());
    if (session != null) manager.forget(e.getPlayer(), session);
  }

  @EventHandler(ignoreCancelled = true)
  public void onchat(AsyncChatEvent e) {
    var session = manager.getInstance(e.getPlayer());
    if (session == null) return;
    String msg = PlainTextComponentSerializer.plainText().serialize(e.message());
    e.setCancelled(session.handleChatInput(msg));
  }
}
