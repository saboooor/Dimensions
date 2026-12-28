package me.xxastaspastaxx.dimensions.addons.portalbleportals;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsUtils;
import me.xxastaspastaxx.dimensions.commands.DimensionsCommand;
import me.xxastaspastaxx.dimensions.completePortal.PortalFrame;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class SpawnPortalCommand extends DimensionsCommand {
  private static final Set<String> FLAGS =
      Set.of(
          "portal",
          "player",
          "width",
          "height",
          "public",
          "time",
          "timeeffects",
          "uses",
          "location",
          "world");
  private final DimensionsPortablePortals main;

  public SpawnPortalCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand,
      DimensionsPortablePortals main) {
    super(command, args, aliases, description, permission, adminCommand);
    this.main = main;
  }

  private static Map<String, String> parse(String[] args) {
    Map<String, String> options = new HashMap<>();
    for (int i = 1; i < args.length; i += 2) {
      String flag = args[i];
      if (!flag.startsWith("-"))
        throw new IllegalArgumentException("Expected an option before " + flag);
      String key = flag.substring(1).toLowerCase(Locale.ROOT);
      if (!FLAGS.contains(key)) throw new IllegalArgumentException("Unknown option " + flag);
      if (i + 1 >= args.length || args[i + 1].isBlank() || args[i + 1].matches("-[a-zA-Z].*")) {
        throw new IllegalArgumentException("Missing value for " + flag);
      }
      if (options.putIfAbsent(key, args[i + 1]) != null)
        throw new IllegalArgumentException("Repeated option " + flag);
    }
    if (!options.containsKey("portal"))
      throw new IllegalArgumentException("Specify -portal <portal>");
    return options;
  }

  private static int number(String value, String name, int min, int max) {
    try {
      int parsed = Integer.parseInt(value);
      if (parsed >= min && parsed <= max) return parsed;
    } catch (NumberFormatException ignored) {
    }
    throw new IllegalArgumentException(
        name + " must be a whole number between " + min + " and " + max);
  }

  private static Location coordinates(Player target, String value) {
    if (value == null) return null;
    String[] parts = value.split(",", -1);
    if (parts.length == 3) {
      try {
        var location =
            new Location(
                target.getWorld(),
                Double.parseDouble(parts[0]),
                Double.parseDouble(parts[1]),
                Double.parseDouble(parts[2]));
        location.checkFinite();
        return location;
      } catch (IllegalArgumentException ignored) {
      }
    }
    throw new IllegalArgumentException("Use -location x,y,z with three finite coordinates");
  }

  private static List<String> effects(String value, int time) {
    if (value == null) return List.of();
    if (time == 0) throw new IllegalArgumentException("-timeEffects requires a positive -time");
    var entries = List.of(value.split(",", -1));
    for (String entry : entries) {
      String[] pair = entry.split("->", -1);
      if (pair.length != 2 || pair[1].isBlank())
        throw new IllegalArgumentException("Use -timeEffects milliseconds->pack,...");
      number(pair[0], "Effect delay in milliseconds", 50, time);
    }
    return entries;
  }

  @Override
  public void execute(CommandSender sender, String[] args) {
    Player target;
    CustomPortal portal;
    int width, height, time, maxUses;
    boolean isPublic;
    Location forceLocation;
    String forceWorld;
    List<String> timeEffects;
    try {
      var options = parse(args);
      target =
          options.containsKey("player")
              ? Bukkit.getPlayer(options.get("player"))
              : sender instanceof Player player ? player : null;
      if (target == null)
        throw new IllegalArgumentException("Specify an online player with -player");
      portal = Dimensions.getCustomPortalManager().getCustomPortal(options.get("portal"));
      if (portal == null)
        throw new IllegalArgumentException("Unknown portal " + options.get("portal"));
      if (!portal.isEnabled()) throw new IllegalArgumentException("This portal type is disabled");

      // Geometry stores each span (block count minus one) in a signed byte.
      width =
          number(
              options.getOrDefault("width", "4"),
              "-width",
              Math.max(3, portal.getMinimumWidth()),
              Math.min(PortalFrame.MAX_SIZE, portal.getMaximumWidth()));
      height =
          number(
              options.getOrDefault("height", "5"),
              "-height",
              Math.max(3, portal.getMinimumHeight()),
              Math.min(PortalFrame.MAX_SIZE, portal.getMaximumHeight()));
      String access = options.getOrDefault("public", "true");
      if (!access.equalsIgnoreCase("true") && !access.equalsIgnoreCase("false"))
        throw new IllegalArgumentException("-public must be true or false");
      isPublic = Boolean.parseBoolean(access);
      time = number(options.getOrDefault("time", "0"), "-time", 0, Integer.MAX_VALUE / 1000) * 1000;
      maxUses = number(options.getOrDefault("uses", "0"), "-uses", 0, Integer.MAX_VALUE);
      timeEffects = effects(options.get("timeeffects"), time);
      if (time > 0
          && Dimensions.getAddonManager().getAddonByName("DimensionsTimedPortalsAddon") == null)
        throw new IllegalArgumentException("-time requires the Timed Portals addon");
      if (maxUses > 0
          && Dimensions.getAddonManager().getAddonByName("DimensionsLimitedUsesAddon") == null)
        throw new IllegalArgumentException("-uses requires the Limited Uses addon");
      forceLocation = coordinates(target, options.get("location"));
      forceWorld = options.get("world");
      if (forceWorld != null && Bukkit.getWorld(forceWorld) == null)
        throw new IllegalArgumentException("Unknown or unloaded world " + forceWorld);
    } catch (IllegalArgumentException error) {
      sender.sendMessage("§7[§cDimensions§7] §c" + error.getMessage());
      return;
    }

    Block targetBlock = null;
    for (Block block : target.getLineOfSight(null, 5)) {
      targetBlock = block;
      if (!DimensionsUtils.isAir(block)) break;
    }
    if (targetBlock == null) {
      sender.sendMessage("§7[§cDimensions§7] §cNo block in sight");
      return;
    }

    main.buildSizedPortal(
        portal,
        target,
        targetBlock.getLocation(),
        DimensionsUtils.isBlockFacezAxis(DimensionsUtils.yawToFace(target.getLocation().getYaw())),
        width,
        height,
        isPublic,
        time,
        timeEffects,
        maxUses,
        forceLocation,
        forceWorld);
  }
}
