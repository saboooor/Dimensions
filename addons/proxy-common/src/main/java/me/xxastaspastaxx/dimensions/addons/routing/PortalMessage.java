package me.xxastaspastaxx.dimensions.addons.routing;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

/** Read the complete backend packet before starting an asynchronous server connection. */
public record PortalMessage(Action action, String destination, byte[] payload) {
  public enum Action {
    USE,
    LINK,
    UNLINK
  }

  public static PortalMessage read(byte[] bytes, String source, UUID player, PortalRoutes routes) {
    try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
      return switch (in.readUTF().toLowerCase(Locale.ROOT)) {
        case "useportal" -> {
          String uuid = in.readUTF();
          if (!player.toString().equalsIgnoreCase(uuid)) yield null;
          String portal = in.readUTF();
          String link = in.readUTF();
          String target =
              routes.destination(source, portal, link.equals("null") ? null : server(link));
          if (target == null || portal.isBlank()) yield null;
          String origin = withServer(in.readUTF(), source);
          String min = coordinates(in.readUTF());
          String max = coordinates(in.readUTF());
          yield new PortalMessage(
              Action.USE, target, encode("UsePortalSpigot", uuid, portal, link, origin, min, max));
        }
        case "linkportal" -> {
          String origin = in.readUTF();
          yield new PortalMessage(
              Action.LINK,
              server(origin),
              encode("LinkPortal", origin, withServer(in.readUTF(), source)));
        }
        case "unlinkportal" ->
            new PortalMessage(
                Action.UNLINK,
                null,
                encode("UnlinkPortal", in.readUTF(), withServer(in.readUTF(), source)));
        default -> null;
      };
    } catch (IOException | IllegalArgumentException malformed) {
      return null;
    }
  }

  private static String coordinates(String value) {
    String[] parts = value.split(",", -1);
    if (parts.length != 3) throw new IllegalArgumentException("Expected three coordinates");
    for (String part : parts) {
      if (!Double.isFinite(Double.parseDouble(part)))
        throw new IllegalArgumentException("Invalid coordinate");
    }
    return value;
  }

  private static String server(String address) {
    String[] parts = address.split(", ", 3);
    if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank())
      throw new IllegalArgumentException("Invalid portal location");
    coordinates(parts[2]);
    return parts[0];
  }

  private static String withServer(String address, String source) {
    return source + address.substring(server(address).length());
  }

  private static byte[] encode(String... fields) throws IOException {
    var bytes = new ByteArrayOutputStream();
    try (var out = new DataOutputStream(bytes)) {
      for (String field : fields) out.writeUTF(field);
    }
    return bytes.toByteArray();
  }
}
