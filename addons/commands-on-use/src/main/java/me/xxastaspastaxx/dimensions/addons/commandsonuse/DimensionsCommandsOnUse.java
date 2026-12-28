package me.xxastaspastaxx.dimensions.addons.commandsonuse;

import java.util.List;
import java.util.regex.Pattern;
import me.clip.placeholderapi.PlaceholderAPI;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalIgniteCause;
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
    if (commandsOBJ == null) return;

    CustomPortal portal = complete.getCustomPortal();

    Location loc = complete.getCenter();
    Location newLoc = e.getDestinationOverride();
    if (newLoc == null)
      newLoc =
          (e.getDestinationPortal() == null)
              ? complete.getDestinationLocation(null, null)
              : e.getDestinationPortal().getCenter();

    Entity entity = e.getEntity();

    @SuppressWarnings("unchecked")
    List<String> commands = (List<String>) commandsOBJ;

    for (String str : commands) {
      str =
          str.replace("%portal%", portal.getDisplayName())
              .replace("%name%", portal.getPortalId())
              .replace("%originalWorld%", loc.getWorld().getName())
              .replace("%originalX%", loc.getX() + "")
              .replace("%originalY%", loc.getY() + "")
              .replace("%originalZ%", loc.getZ() + "")
              .replace("%zAxis%", complete.getPortalGeometry().iszAxis() + "")
              .replace(
                  "%entity%",
                  (entity instanceof Player)
                      ? entity.getName()
                      : entity
                          .getType()
                          .name()
                          .toLowerCase()
                          .replace("_", " ")
                          .replace("%entityID%", entity.getUniqueId().toString()));
      if (newLoc != null)
        str =
            str.replace("%destinationWorld%", newLoc.getWorld().getName())
                .replace("%destinationX%", newLoc.getX() + "")
                .replace("%destinationY%", newLoc.getY() + "")
                .replace("%destinationZ%", newLoc.getZ() + "");

      if (entity instanceof Player && placeholderEnabled)
        str = PlaceholderAPI.setPlaceholders((Player) entity, str);

      String[] spl = str.split(";");
      String sender = spl[0];
      String precond = spl[1];

      if (!eval(precond)) {
        continue;
      }

      String cmd = str.substring(sender.length() + precond.length() + 2);

      if (sender.contentEquals("console")) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
      } else if (sender.contentEquals("player") && entity instanceof Player) {
        ((Player) entity).performCommand(cmd);
      }
    }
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

    if (portalConfig.getBoolean("Addon.DisableTeleport", false)) {
      setOption(portal, "disableTp", true);
    }
    setOption(portal, "commandsOnUse", strs);
  }
}
