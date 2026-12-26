package me.xxastaspastaxx.dimensions.builder;

import java.util.HashMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

public class CreatePortalManager {
  public static HashMap<Player, CreatePortalInstance> map = new HashMap<>();

  private final Dimensions plugin;

  public CreatePortalManager(Dimensions pl) {
    plugin = pl;
    Bukkit.getPluginManager().registerEvents(new CreatePortalListener(this), pl);
  }

  /** Release the previous portal types and menus during reload or disable. */
  public void cancel() {
    HashMap<Player, CreatePortalInstance> open;
    synchronized (map) {
      open = new HashMap<>(map);
      map.clear();
    }
    open.forEach(
        (player, session) -> {
          Runnable close =
              () -> {
                if (session.owns(player.getOpenInventory().getTopInventory()))
                  player.closeInventory();
              };
          if (Bukkit.isOwnedByCurrentRegion(player)) close.run();
          else if (plugin.isEnabled())
            DimensionsScheduler.runEntityDelayed(player, plugin, close, null, 1);
        });
  }

  public void handle(Player p) {
    var session = getInstance(p);
    if (session != null) {
      session.open();
    } else {
      var created = new CreatePortalInstance(p, true);
      synchronized (map) {
        map.put(p, created);
      }
    }
  }

  public boolean hasInstance(Player p) {
    return getInstance(p) != null;
  }

  public boolean click(
      Player p, Inventory inv, int rawSlot, boolean rightClick, boolean shiftClick) {
    var session = getInstance(p);
    return session != null && session.click(inv, rawSlot, rightClick, shiftClick);
  }

  public CreatePortalInstance getInstance(Player p) {
    synchronized (map) {
      return map.get(p);
    }
  }

  void forget(Player p, CreatePortalInstance session) {
    synchronized (map) {
      map.remove(p, session);
    }
  }

  public void clear(Player p) {
    var session = getInstance(p);
    if (session == null) return;
    forget(p, session);
    if (session.owns(p.getOpenInventory().getTopInventory())) p.closeInventory();
  }
}
