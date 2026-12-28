package me.xxastaspastaxx.dimensions.addons.routing;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Shared by both proxy JARs so route priority and malformed entries behave identically. */
public final class PortalRoutes {
  private final String fallback;
  private final Map<String, String> general;
  private final Map<String, ? extends Map<String, String>> overrides;

  public PortalRoutes(
      String fallback,
      Map<String, String> general,
      Map<String, ? extends Map<String, String>> overrides) {
    this.fallback = fallback == null ? "" : fallback.trim();
    this.general = general;
    this.overrides = overrides;
  }

  public static PortalRoutes parse(String fallback, List<?> entries, Consumer<String> warn) {
    var general = new HashMap<String, String>();
    var overrides = new HashMap<String, Map<String, String>>();
    if (entries != null) {
      for (int i = 0; i < entries.size(); i++) {
        String[] fields =
            entries.get(i) instanceof String text ? text.split("->", -1) : new String[0];
        if ((fields.length != 2 && fields.length != 3)
            || Arrays.stream(fields).anyMatch(String::isBlank)) {
          warn.accept(
              "Ignoring invalid Portals entry "
                  + (i + 1)
                  + ". Expected portal->target or source->portal->target.");
          continue;
        }
        Arrays.setAll(fields, n -> fields[n].trim());
        if (fields.length == 2) general.put(fields[0], fields[1]);
        else
          overrides
              .computeIfAbsent(fields[0], ignored -> new HashMap<>())
              .put(fields[1], fields[2]);
      }
    }
    return new PortalRoutes(fallback, general, overrides);
  }

  public String destination(String source, String portal, String linkedServer) {
    if (linkedServer != null) return usable(source, linkedServer) ? linkedServer : null;
    var local = overrides.get(source);
    String selected = local == null ? null : local.get(portal);
    if (selected == null) selected = general.get(portal);
    if (usable(source, selected)) return selected;
    return usable(source, fallback) ? fallback : null;
  }

  private static boolean usable(String source, String destination) {
    return destination != null && !destination.isBlank() && !destination.equalsIgnoreCase(source);
  }
}
