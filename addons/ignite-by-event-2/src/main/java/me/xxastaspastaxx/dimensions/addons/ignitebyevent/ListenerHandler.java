package me.xxastaspastaxx.dimensions.addons.ignitebyevent;

import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ItemSpawnEvent;

public class ListenerHandler implements Listener {

  private final Dimensions pl;
  private final DimensionsIgniteByEvent main;
  private volatile boolean closed;

  public ListenerHandler(Dimensions pl, DimensionsIgniteByEvent main) {
    this.main = main;
    this.pl = pl;
    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  void close() {
    closed = true;
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void event(ItemSpawnEvent e) {
    Item item = e.getEntity();
    var stack = item.getItemStack();
    var matches =
        main.getHandler(DropItem.class).stream().filter(i -> i.isAccepted(stack)).toList();
    if (!matches.isEmpty()) checkDrop(item, matches, null);
  }

  // Follow only matching drops, on the region owning the item. A retired item needs no cleanup.
  private void checkDrop(Item item, List<HandledIgniteEvents> matches, Location previous) {
    DimensionsScheduler.runEntityDelayed(
        item,
        pl,
        () -> {
          if (closed || !item.isValid()) return;
          Location current = item.getLocation();
          if (current.equals(previous)) return;
          var stack = item.getItemStack();
          for (var trigger : matches) {
            if (!trigger.isAccepted(stack) || !trigger.ignite(current)) continue;
            if (DimensionsSettings.consumeItems && item.isValid()) {
              if (stack.getAmount() <= 1) item.remove();
              else {
                stack.setAmount(stack.getAmount() - 1);
                item.setItemStack(stack);
              }
            }
            return;
          }
          checkDrop(item, matches, current);
        },
        null,
        DimensionsSettings.updateEveryTick);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void event(EntityDeathEvent e) {
    var matches =
        main.getHandler(EntityDeath.class).stream()
            .filter(trigger -> trigger.isAccepted(e.getEntity()))
            .toList();
    if (matches.isEmpty()) return;

    Location location = e.getEntity().getLocation();
    DimensionsScheduler.runDelayed(
        pl,
        location,
        () -> {
          if (closed) return;
          for (var trigger : matches) {
            if (trigger.ignite(location)) return;
          }
        },
        1);
  }
}
