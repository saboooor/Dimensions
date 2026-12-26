package me.xxastaspastaxx.dimensions.addons.patreoncosmetics;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import me.xxastaspastaxx.dimensions.addons.patreoncosmetics.cosmetics.CosmeticEffect;

/** Publishes async lookups only to the login that requested them. */
final class CosmeticSessions {
  private final HashMap<UUID, HashMap<String, CosmeticEffect>> active = new HashMap<>();
  private final HashMap<UUID, Object> pending = new HashMap<>();
  // Retain the existing 30-minute lookup interval separately from session opt-outs.
  private final Cache<UUID, HashMap<String, CosmeticEffect>> recent =
      CacheBuilder.newBuilder().maximumSize(2048).expireAfterWrite(30, TimeUnit.MINUTES).build();

  /** Null means the local configuration or a recent lookup handled this login. */
  synchronized Object begin(UUID player, HashMap<String, CosmeticEffect> configured) {
    end(player);
    var effects = configured != null ? configured : recent.getIfPresent(player);
    if (effects != null) {
      if (!effects.isEmpty()) active.put(player, new HashMap<>(effects));
      return null;
    }
    Object request = new Object();
    pending.put(player, request);
    return request;
  }

  /** Empty means a confirmed non-supporter. Failures are not cached. */
  synchronized void complete(UUID player, Object request, HashMap<String, CosmeticEffect> effects) {
    if (!pending.remove(player, request) || effects == null) return;
    recent.put(player, effects);
    if (!effects.isEmpty()) active.put(player, new HashMap<>(effects));
  }

  synchronized void end(UUID player) {
    pending.remove(player);
    active.remove(player);
  }

  synchronized void clear() {
    pending.clear();
    active.clear();
    recent.invalidateAll();
  }

  synchronized HashMap<String, CosmeticEffect> effectsFor(UUID player) {
    return active.get(player);
  }

  // Preserve the public addon's existing live HashMap API.
  HashMap<UUID, HashMap<String, CosmeticEffect>> users() {
    return active;
  }
}
