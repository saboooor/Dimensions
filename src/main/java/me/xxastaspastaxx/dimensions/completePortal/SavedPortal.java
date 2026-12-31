package me.xxastaspastaxx.dimensions.completePortal;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.util.HashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** The on-disk portal format. Coordinates are meaningful even before a world is loaded. */
record SavedPortal(String id, Position center, Position peer, String tags) {
  record Position(String world, double x, double y, double z) {
    Position {
      if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
        throw new IllegalArgumentException("Expected finite portal coordinates in " + world);
    }

    static Position read(JsonObject row, String worldKey, String prefix) {
      return new Position(
          text(row, worldKey),
          coordinate(row, prefix + "X"),
          coordinate(row, prefix + "Y"),
          coordinate(row, prefix + "Z"));
    }

    static Position of(CompletePortal portal) {
      Location center = portal.getCenter();
      return new Position(portal.getWorld().getName(), center.getX(), center.getY(), center.getZ());
    }

    Location resolve() {
      World loaded = Bukkit.getWorld(world);
      return loaded == null ? null : new Location(loaded, x, y, z);
    }

    void write(JsonObject row, String worldKey, String prefix) {
      row.addProperty(worldKey, world);
      row.addProperty(prefix + "X", x);
      row.addProperty(prefix + "Y", y);
      row.addProperty(prefix + "Z", z);
    }
  }

  static SavedPortal read(JsonObject row) {
    return new SavedPortal(
        text(row, "customPortal"),
        Position.read(row, "world", "center"),
        row.has("linkedPortalWorld")
            ? Position.read(row, "linkedPortalWorld", "linkedPortalCenter")
            : null,
        row.has("portalTags") && !row.get("portalTags").isJsonNull()
            ? text(row, "portalTags")
            : null);
  }

  HashMap<String, Object> readTags(Gson gson) {
    return tags == null
        ? null
        : gson.fromJson(tags, new TypeToken<HashMap<String, Object>>() {}.getType());
  }

  static JsonObject withoutLink(JsonObject original) {
    // An asynchronous writer may still be using the original row.
    var row = original.deepCopy();
    row.remove("linkedPortalWorld");
    row.remove("linkedPortalCenterX");
    row.remove("linkedPortalCenterY");
    row.remove("linkedPortalCenterZ");
    return row;
  }

  static JsonObject snapshot(CompletePortal portal, Position waitingPeer, Gson gson) {
    var row = new JsonObject();
    row.addProperty("customPortal", portal.getCustomPortal().getPortalId());
    Position.of(portal).write(row, "world", "center");
    CompletePortal linked = portal.getLinkedPortal();
    Position destination = linked == null ? waitingPeer : Position.of(linked);
    if (destination != null) destination.write(row, "linkedPortalWorld", "linkedPortalCenter");
    row.addProperty("portalTags", gson.toJson(portal.getTags()));
    return row;
  }

  private static String text(JsonObject row, String key) {
    JsonElement value = row.get(key);
    if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
      throw new IllegalArgumentException("Expected text for " + key);
    return value.getAsString();
  }

  private static double coordinate(JsonObject row, String key) {
    JsonElement value = row.get(key);
    if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
      throw new IllegalArgumentException("Expected a number for " + key);
    return value.getAsDouble();
  }
}
