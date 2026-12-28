package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import java.util.ArrayList;
import java.util.List;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;

/** Persist per-instance restrictions in the same snapshot as portalUses and restoreBlocks. */
final class PortableLimits {
  private static final String USES = "portableMaxUses";
  private static final String TIME = "portableLifetimeMillis";
  private static final String CREATED = "portableCreatedAt";
  private static final String EFFECTS = "portableTimeEffects";

  private PortableLimits() {}

  static void save(CompletePortal portal, int maxUses, int time, List<String> effects, long now) {
    if (maxUses > 0) {
      portal.setTag(USES, maxUses);
      limitUses(portal, maxUses);
    }
    if (time > 0) {
      var schedule = effects == null ? List.<String>of() : List.copyOf(effects);
      portal.setTag(TIME, time);
      portal.setTag(CREATED, now);
      portal.setTag(EFFECTS, schedule);
      countdown(portal, time, schedule);
    }
  }

  static boolean restore(CompletePortal portal, long now) {
    Object uses = portal.getTag(USES);
    Object duration = portal.getTag(TIME);
    // A cancelled restore keeps the row pending for the next load, including when a dependency
    // has been temporarily removed. Never restore a restricted portal as an unlimited one.
    if (uses != null) {
      if (!positiveInteger(uses, Integer.MAX_VALUE)
          || Dimensions.getAddonManager().getAddonByName("DimensionsLimitedUsesAddon") == null)
        return false;
      limitUses(portal, ((Number) uses).intValue());
    }
    if (duration == null) return portal.getTag(CREATED) == null;
    Object start = portal.getTag(CREATED);
    if (!positiveInteger(duration, Integer.MAX_VALUE)
        || !positiveInteger(start, Long.MAX_VALUE)
        || Dimensions.getAddonManager().getAddonByName("DimensionsTimedPortalsAddon") == null)
      return false;

    long elapsed = Math.max(0, now - ((Number) start).longValue());
    int lifetime = ((Number) duration).intValue();
    var remaining = new ArrayList<String>();
    if (portal.getTag(EFFECTS) instanceof List<?> effects) {
      for (Object effect : effects) {
        if (!(effect instanceof String text)) continue;
        int arrow = text.indexOf("->");
        if (arrow < 1) continue;
        try {
          int delay = Integer.parseInt(text.substring(0, arrow).trim());
          if (delay > elapsed && delay <= lifetime)
            remaining.add((delay - elapsed) + text.substring(arrow));
        } catch (NumberFormatException ignored) {
          // An invalid optional visual effect does not change the portal lifetime.
        }
      }
    }
    // An overdue portal must register before Timed Portals can close and restore its blocks.
    countdown(portal, (int) Math.max(1, lifetime - elapsed), remaining);
    return true;
  }

  static boolean expired(CompletePortal portal, long now) {
    return portal.getTag(TIME) instanceof Number lifetime
        && portal.getTag(CREATED) instanceof Number start
        && now - start.longValue() >= lifetime.longValue();
  }

  private static boolean positiveInteger(Object value, long maximum) {
    return value instanceof Number n
        && n.doubleValue() > 0
        && n.doubleValue() <= maximum
        && n.doubleValue() == n.longValue();
  }

  private static void limitUses(CompletePortal portal, int uses) {
    DimensionsAddon.setOption(portal, "limitedUses", uses);
    DimensionsAddon.setOption(portal, "limitedUsesAction", "Close");
  }

  private static void countdown(CompletePortal portal, int delay, List<String> effects) {
    DimensionsAddon.setOption(portal, "timedPortalsDestroyAfter", delay);
    DimensionsAddon.setOption(portal, "timedPortalsAction", "Close");
    DimensionsAddon.setOption(portal, "timedPortalsEffects", effects);
  }
}
