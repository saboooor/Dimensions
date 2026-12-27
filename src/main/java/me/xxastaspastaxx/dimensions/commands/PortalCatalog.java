package me.xxastaspastaxx.dimensions.commands;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Fetch the UUID-specific catalog off the game thread. Only the viewer opens an inventory. */
final class PortalCatalog {
  private record Snapshot(List<CachedPortal> portals, long loadedAt) {}

  private static final long CACHE_NANOS = TimeUnit.HOURS.toNanos(30);
  private static final Gson GSON = new Gson();
  private final ConcurrentMap<UUID, Snapshot> cache = new ConcurrentHashMap<>();
  private final ConcurrentMap<UUID, Object> pending = new ConcurrentHashMap<>();

  void cancel(UUID id) {
    pending.remove(id);
  }

  void forget(UUID id) {
    cancel(id);
    cache.remove(id);
  }

  void show(Player player, boolean refresh, Consumer<List<CachedPortal>> display) {
    UUID id = player.getUniqueId();
    Snapshot previous = cache.get(id);
    if (!refresh && previous != null && System.nanoTime() - previous.loadedAt() < CACHE_NANOS) {
      display.accept(previous.portals());
      return;
    }

    Object request = new Object();
    if (pending.putIfAbsent(id, request) != null) return;
    Dimensions plugin = Dimensions.getInstance();
    DimensionsCommandManager commands = Dimensions.getCommandManager();
    player.sendMessage(Component.text("Fetching portals..."));
    Runnable discard = () -> pending.remove(id, request);
    try {
      DimensionsScheduler.runAsync(
          plugin,
          () -> {
            Snapshot snapshot = fetch(plugin, id);
            if (pending.get(id) != request) return;
            try {
              var task =
                  DimensionsScheduler.runEntityDelayed(
                      player,
                      plugin,
                      () -> {
                        if (!pending.remove(id, request)
                            || !player.isOnline()
                            || commands != Dimensions.getCommandManager()) return;
                        if (snapshot == null) {
                          player.sendMessage(
                              Component.text(
                                  previous == null
                                      ? "Could not fetch portals. Please try again."
                                      : "Could not refresh portals. Showing your last results."));
                          if (previous != null) display.accept(previous.portals());
                          return;
                        }
                        cache.put(id, snapshot);
                        display.accept(snapshot.portals());
                      },
                      discard,
                      1);
              if (task == null) discard.run();
            } catch (RuntimeException e) {
              discard.run();
              plugin.getLogger().log(Level.WARNING, "Could not schedule portal catalog display", e);
            }
          });
    } catch (RuntimeException e) {
      discard.run();
      player.sendMessage(Component.text("Could not fetch portals. Please try again."));
      plugin.getLogger().log(Level.WARNING, "Could not schedule portal catalog fetch", e);
    }
  }

  private Snapshot fetch(Dimensions plugin, UUID id) {
    try {
      String json =
          PortalsCommand.readStringFromURL(
              Dimensions.WEBSITE_URL
                  + "/api/portalData.php/?all="
                  + id.toString().replace("-", ""));
      LinkedHashMap<String, HashMap<String, Object>> data =
          GSON.fromJson(
              json, new TypeToken<LinkedHashMap<String, HashMap<String, Object>>>() {}.getType());
      if (data == null) throw new IOException("Empty catalog response");
      List<CachedPortal> portals = new ArrayList<>();
      data.forEach((key, row) -> portals.add(CachedPortal.create(key, row)));
      return new Snapshot(List.copyOf(portals), System.nanoTime());
    } catch (IOException | RuntimeException e) {
      plugin.getLogger().log(Level.WARNING, "Could not fetch the portal catalog", e);
      return null;
    }
  }
}
