package me.xxastaspastaxx.dimensions;

import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;

/** A sound prepared once for an entrance, including keys supplied by a client resource pack. */
@FunctionalInterface
public interface PortalSound {
  void play(World world, Location location, float volume, float pitch);

  /** A missing option uses the default. Explicit silence and invalid keys need no playback task. */
  static PortalSound prepare(Object option, Sound fallback) {
    Object value = option == null ? fallback : option;
    if (value instanceof Sound sound) return builtin(sound);
    if (!(value instanceof String text)) return null;
    String name = text.trim();
    if (name.isEmpty() || name.equalsIgnoreCase("none")) return null;
    Sound constant = legacy(name);
    if (constant != null) return builtin(constant);
    String key = name.toLowerCase(Locale.ROOT);
    if (NamespacedKey.fromString(key) == null) return null;
    // Pack sounds need not exist in the server registry. Preserve underscores in their keys.
    return (world, location, volume, pitch) -> world.playSound(location, key, volume, pitch);
  }

  private static PortalSound builtin(Sound sound) {
    return (world, location, volume, pitch) -> world.playSound(location, sound, volume, pitch);
  }

  /** Both enum-based and registry-based Paper versions expose the legacy constants as fields. */
  static Sound legacy(String name) {
    if (name.contains(".") || name.contains(":")) return null;
    try {
      Object value = Sound.class.getField(name.toUpperCase(Locale.ROOT)).get(null);
      return value instanceof Sound sound ? sound : null;
    } catch (ReflectiveOperationException | SecurityException ignored) {
      return null;
    }
  }
}
