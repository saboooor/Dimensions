package me.xxastaspastaxx.dimensions.addons.particles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Reads a pack section once. Each execution has its own variables and a shared nested-loop limit.
 */
final class ParticleScript {
  static final int MAX_STEPS = 65_536;
  private static final int MAX_DEPTH = 16;
  private static final Pattern OPERATOR = Pattern.compile("==|!=|<=|>=|<|>");
  private final List<Step> steps;

  private interface Step {
    void run(Execution execution);
  }

  static final class Budget {
    final BooleanSupplier active;
    int remaining = MAX_STEPS;

    Budget(BooleanSupplier active) {
      this.active = active;
    }

    boolean next() {
      return remaining-- > 0 && active.getAsBoolean() && !Thread.currentThread().isInterrupted();
    }
  }

  private static final class Execution {
    final ParticlePack pack;
    final HashMap<String, Double> locals;
    final Budget budget;
    final Consumer<String> command;

    Execution(
        ParticlePack pack,
        HashMap<String, Double> locals,
        Budget budget,
        Consumer<String> command) {
      this.pack = pack;
      this.locals = locals;
      this.budget = budget;
      this.command = command;
    }

    double eval(String value) {
      return pack.eval(value, locals);
    }

    void run(List<Step> steps) {
      for (Step step : steps) {
        if (!budget.next()) return;
        step.run(this);
      }
    }
  }

  ParticleScript(ConfigurationSection section) {
    List<Step> parsed = new ArrayList<>();
    lines(parsed, section.getStringList("play"));
    if (section.isList("for")) lines(parsed, section.getStringList("for"));
    else parse(parsed, section.getConfigurationSection("for"), 0);
    steps = List.copyOf(parsed);
  }

  // Small countdown bursts should finish before a portal can expire on the same tick.
  boolean isShortBurst() {
    return steps.size() <= 32 && steps.stream().noneMatch(Loop.class::isInstance);
  }

  boolean isEmpty() {
    return steps.isEmpty();
  }

  boolean run(
      ParticlePack pack,
      HashMap<String, Double> variables,
      BooleanSupplier active,
      Consumer<String> command) {
    return run(pack, variables, new Budget(active), command);
  }

  boolean run(
      ParticlePack pack,
      HashMap<String, Double> variables,
      Budget budget,
      Consumer<String> command) {
    new Execution(pack, variables, budget, command).run(steps);
    return budget.remaining >= 0;
  }

  private static void lines(List<Step> steps, List<String> commands) {
    for (String line : commands) {
      String trimmed = line.trim();
      if (!trimmed.isEmpty()) steps.add(execution -> execution.command.accept(trimmed));
    }
  }

  private static void parse(List<Step> steps, ConfigurationSection section, int depth) {
    if (section == null) return;
    for (String key : section.getKeys(false)) {
      if (!key.contains(";")) {
        lines(steps, section.getStringList(key));
        continue;
      }
      if (depth >= MAX_DEPTH) continue;
      String[] parts = key.split(";", -1);
      if (parts.length != 3) continue;
      String[] initial = parts[0].split("=", 2);
      String[] update = parts[2].split("=", 2);
      var comparison = OPERATOR.matcher(parts[1]);
      if (initial.length != 2 || update.length != 2 || !comparison.find()) continue;
      String name = initial[0].trim();
      if (name.isEmpty() || !name.equals(update[0].trim())) continue;
      List<Step> body = new ArrayList<>();
      if (section.isList(key)) lines(body, section.getStringList(key));
      else parse(body, section.getConfigurationSection(key), depth + 1);
      if (!body.isEmpty())
        steps.add(
            new Loop(
                name,
                initial[1],
                parts[1].substring(0, comparison.start()),
                comparison.group(),
                parts[1].substring(comparison.end()),
                update[1],
                List.copyOf(body)));
    }
  }

  private record Loop(
      String name,
      String start,
      String left,
      String operator,
      String right,
      String update,
      List<Step> body)
      implements Step {
    private boolean matches(Execution e) {
      double a = e.eval(left);
      double b = e.eval(right);
      if (a == Double.MAX_VALUE || b == Double.MAX_VALUE) return false;
      return switch (operator) {
        case "==" -> a == b;
        case "!=" -> a != b;
        case "<=" -> a <= b;
        case ">=" -> a >= b;
        case "<" -> a < b;
        case ">" -> a > b;
        default -> false;
      };
    }

    @Override
    public void run(Execution e) {
      double value = e.eval(start);
      if (value == Double.MAX_VALUE) return;
      Double previous = e.locals.put(name, value);
      try {
        while (e.budget.next() && matches(e)) {
          e.run(body);
          double next = e.eval(update);
          if (next == Double.MAX_VALUE || value == next) break;
          e.locals.put(name, next);
          value = next;
        }
      } finally {
        if (previous == null) e.locals.remove(name);
        else e.locals.put(name, previous);
      }
    }
  }
}
