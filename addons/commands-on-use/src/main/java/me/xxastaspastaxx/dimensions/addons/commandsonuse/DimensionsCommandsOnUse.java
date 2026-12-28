package me.xxastaspastaxx.dimensions.addons.commandsonuse;

import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.regex.Pattern;
import me.clip.placeholderapi.PlaceholderAPI;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
import me.xxastaspastaxx.dimensions.customportal.PortalConfiguration;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

public class DimensionsCommandsOnUse extends DimensionsAddon implements Listener {

  private Plugin pl;
  private boolean placeholderEnabled;

  public DimensionsCommandsOnUse() {
    super(
        "DimensionsCommandsOnUseAddon",
        "4.0.0",
        "Execute commands when using a portal",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions main) {
    this.pl = main;

    placeholderEnabled = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;

    Bukkit.getPluginManager().registerEvents(this, pl);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void onPortalIgnite(CustomPortalIgniteEvent e) {
    CompletePortal complete = e.getCompletePortal();
    if (getOption(complete, "disableTp") != null
        && e.getCause() == CustomPortalIgniteCause.EXIT_PORTAL) {
      e.setCancelled(true);
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOWEST)
  public void onPortalUse(CustomPortalUseEvent e) {
    CompletePortal complete = e.getCompletePortal();
    if (getOption(complete, "disableTp") != null) {
      e.setDestinationPortal(null);
      e.disableTeleport();
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void postPortalUse(CustomPortalUseEvent e) {

    CompletePortal complete = e.getCompletePortal();

    if (!e.isManagedTeleport() && e.isTeleportDisabled()) complete.pushToHold(e.getEntity());
    Object commandsOBJ = getOption(complete, "commandsOnUse");
    if (!(commandsOBJ instanceof List<?> commands) || commands.isEmpty()) return;
    Location newLoc = e.getDestinationOverride();
    if (newLoc == null)
      newLoc =
          (e.getDestinationPortal() == null)
              ? complete.getDestinationLocation(null, null)
              : e.getDestinationPortal().getCenter();

    Entity entity = e.getEntity();

    for (Object entry : commands) {
      if (!(entry instanceof String line)) continue;
      // Delimit fields before expanding placeholders. Command arguments may contain semicolons.
      String[] fields = line.split(";", 3);
      if (fields.length != 3 || fields[2].isBlank()) continue;
      String sender = fields[0].trim();
      if (!sender.equals("console") && !(sender.equals("player") && entity instanceof Player))
        continue;
      try {
        if (!eval(expand(fields[1], complete, entity, newLoc))) continue;
        String command = expand(fields[2], complete, entity, newLoc).stripLeading();
        if (command.isEmpty()) continue;
        if (sender.equals("console")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        else ((Player) entity).performCommand(command);
      } catch (RuntimeException error) {
        pl.getLogger()
            .log(
                Level.WARNING,
                "Error executing a portal command for " + complete.getCustomPortal().getPortalId(),
                error);
      }
    }
  }

  private String expand(
      String input, CompletePortal complete, Entity entity, Location destination) {
    if (!input.contains("%")) return input;
    CustomPortal portal = complete.getCustomPortal();
    Location loc = complete.getCenter();
    String value =
        input
            .replace("%portal%", portal.getDisplayName())
            .replace("%name%", portal.getPortalId())
            .replace("%originalWorld%", loc.getWorld().getName())
            .replace("%originalX%", Double.toString(loc.getX()))
            .replace("%originalY%", Double.toString(loc.getY()))
            .replace("%originalZ%", Double.toString(loc.getZ()))
            .replace("%zAxis%", Boolean.toString(complete.getPortalGeometry().iszAxis()))
            .replace(
                "%entity%",
                entity instanceof Player
                    ? entity.getName()
                    : entity.getType().name().toLowerCase(Locale.ROOT).replace('_', ' '))
            .replace("%entityID%", entity.getUniqueId().toString());
    if (destination != null && value.contains("%destination"))
      value =
          value
              .replace("%destinationWorld%", destination.getWorld().getName())
              .replace("%destinationX%", Double.toString(destination.getX()))
              .replace("%destinationY%", Double.toString(destination.getY()))
              .replace("%destinationZ%", Double.toString(destination.getZ()));
    return entity instanceof Player player && placeholderEnabled
        ? PlaceholderAPI.setPlaceholders(player, value)
        : value;
  }

  private static final Pattern COMPARISON =
      Pattern.compile("([^<>=!]+)(==|!=|<=|>=|<|>)([^<>=!]+)");

  public boolean eval(String cond) {
    if (cond == null) return false;
    try {
      return evaluate(cond.trim());
    } catch (IllegalArgumentException malformed) {
      return false;
    }
  }

  // Split only at the current depth, preserving arithmetic parentheses within comparisons.
  private static boolean evaluate(String expression) {
    int depth = 0, start = 0, firstClose = -1;
    boolean any = false, group = true;
    for (int i = 0; i < expression.length(); i++) {
      char c = expression.charAt(i);
      if (c == '(') {
        if (++depth > 64) throw new IllegalArgumentException();
      } else if (c == ')') {
        if (--depth < 0) throw new IllegalArgumentException();
        if (depth == 0 && firstClose == -1) firstClose = i;
      } else if (depth == 0 && (expression.startsWith("&&", i) || expression.startsWith("||", i))) {
        group &= evaluate(expression.substring(start, i).trim());
        if (c == '|') {
          any |= group;
          group = true;
        }
        i++;
        start = i + 1;
      }
    }
    if (depth != 0 || expression.isEmpty()) throw new IllegalArgumentException();
    if (start != 0) {
      boolean last = evaluate(expression.substring(start).trim());
      return any || (group && last);
    }
    if (expression.startsWith("(") && firstClose == expression.length() - 1)
      return evaluate(expression.substring(1, firstClose).trim());
    if (expression.equals("true") || expression.equals("false"))
      return Boolean.parseBoolean(expression);
    var comparison = COMPARISON.matcher(expression);
    if (!comparison.matches()) throw new IllegalArgumentException();
    String left = comparison.group(1).trim(), right = comparison.group(3).trim();
    if (left.isEmpty() || right.isEmpty()) throw new IllegalArgumentException();
    String operator = comparison.group(2);
    Double a = number(left), b = number(right);
    if (a == null || b == null) {
      return switch (operator) {
        case "==" -> left.equals(right);
        case "!=" -> !left.equals(right);
        default -> false;
      };
    }
    if (!Double.isFinite(a) || !Double.isFinite(b)) return false;
    return switch (operator) {
      case "==" -> a.doubleValue() == b.doubleValue();
      case "!=" -> a.doubleValue() != b.doubleValue();
      case "<" -> a < b;
      case "<=" -> a <= b;
      case ">" -> a > b;
      case ">=" -> a >= b;
      default -> false;
    };
  }

  public static double calculate(final String str) {
    Double value = number(str);
    return value == null ? Double.MAX_VALUE : value;
  }

  private static Double number(String str) {
    try {
      return new Object() {
        int pos = -1, ch, depth;

        void nextChar() {
          ch = (++pos < str.length()) ? str.charAt(pos) : -1;
        }

        boolean eat(int charToEat) {
          while (ch == ' ') nextChar();
          if (ch == charToEat) {
            nextChar();
            return true;
          }
          return false;
        }

        double parse() {
          nextChar();
          double x = parseExpression();
          if (pos < str.length()) throw new RuntimeException("Unexpected: " + (char) ch);
          return x;
        }

        double parseExpression() {
          double x = parseTerm();
          for (; ; ) {
            if (eat('+')) x += parseTerm(); // addition
            else if (eat('-')) x -= parseTerm(); // subtraction
            else return x;
          }
        }

        double parseTerm() {
          double x = parseFactor();
          for (; ; ) {
            if (eat('*')) x *= parseFactor(); // multiplication
            else if (eat('/')) x /= parseFactor(); // division
            else return x;
          }
        }

        double parseFactor() {
          if (++depth > 128) throw new IllegalArgumentException();
          double value = factor();
          depth--;
          return value;
        }

        double factor() {
          if (eat('+')) return parseFactor(); // unary plus
          if (eat('-')) return -parseFactor(); // unary minus

          double x;
          int startPos = this.pos;
          if (eat('(')) { // parentheses
            x = parseExpression();
            if (!eat(')')) throw new IllegalArgumentException();
          } else if ((ch >= '0' && ch <= '9') || ch == '.' || ch == 'E') { // numbers
            while ((ch >= '0' && ch <= '9') || ch == '.' || ch == 'E') nextChar();
            x = Double.parseDouble(str.substring(startPos, this.pos));
          } else if (ch >= 'a' && ch <= 'z') { // functions
            while (ch >= 'a' && ch <= 'z') nextChar();
            String func = str.substring(startPos, this.pos);
            x = parseFactor();
            if (func.equals("sqrt")) x = Math.sqrt(x);
            else if (func.equals("sin")) x = Math.sin(Math.toRadians(x));
            else if (func.equals("cos")) x = Math.cos(Math.toRadians(x));
            else if (func.equals("tan")) x = Math.tan(Math.toRadians(x));
            else throw new RuntimeException("Unknown function: " + func);
          } else {
            throw new RuntimeException("Unexpected: " + (char) ch);
          }

          if (eat('^')) x = Math.pow(x, parseFactor()); // exponentiation

          return x;
        }
      }.parse();
    } catch (RuntimeException e) {
      return null;
    }
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {

    List<String> strs = portalConfig.getStringList("Addon.Commands");

    if (strs.size() == 0) return;

    if (PortalConfiguration.flag(portalConfig, "Addon.DisableTeleport", false)) {
      setOption(portal, "disableTp", true);
    }
    setOption(portal, "commandsOnUse", strs);
  }
}
