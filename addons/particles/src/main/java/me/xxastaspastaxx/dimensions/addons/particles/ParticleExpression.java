package me.xxastaspastaxx.dimensions.addons.particles;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.regex.Pattern;

/** Evaluates pack variables as numbers, without reparsing a substituted string per variable. */
final class ParticleExpression {
  private static final Pattern NAME = Pattern.compile("\\b[\\p{L}_][\\p{L}\\p{N}_]*\\b");
  private static final int MAX_DEPTH = 64;
  private final String source;
  private final Map<String, Double> locals;
  private final Map<String, Double> globals;
  private int pos;

  ParticleExpression(String source, Map<String, Double> locals, Map<String, Double> globals) {
    this.source = source;
    this.locals = locals;
    this.globals = globals;
  }

  String substitute() {
    return NAME.matcher(source)
        .replaceAll(
            match -> {
              Double value = lookup(match.group());
              return value == null ? match.group() : value.toString();
            });
  }

  private Double lookup(String key) {
    Double value = locals == null ? null : locals.get(key);
    return value == null ? globals.get(key) : value;
  }

  double evaluate() {
    try {
      double value = expression(0);
      if (pos != source.length() || !Double.isFinite(value)) return Double.MAX_VALUE;
      // Preserve the existing eight decimal places without a shared locale-dependent formatter.
      return value == Math.rint(value)
          ? value
          : BigDecimal.valueOf(value).setScale(8, RoundingMode.HALF_EVEN).doubleValue();
    } catch (IllegalArgumentException invalid) {
      return Double.MAX_VALUE;
    }
  }

  private boolean take(char c) {
    while (pos < source.length() && Character.isWhitespace(source.charAt(pos))) pos++;
    if (pos >= source.length() || source.charAt(pos) != c) return false;
    pos++;
    return true;
  }

  private double expression(int depth) {
    double x = term(depth);
    while (true) {
      if (take('+')) x += term(depth);
      else if (take('-')) x -= term(depth);
      else return x;
    }
  }

  private double term(int depth) {
    double x = factor(depth);
    while (true) {
      if (take('*')) x *= factor(depth);
      else if (take('/')) x /= factor(depth);
      else return x;
    }
  }

  private double factor(int depth) {
    if (depth > MAX_DEPTH) throw new IllegalArgumentException();
    if (take('+')) return factor(depth + 1);
    if (take('-')) return -factor(depth + 1);
    double x;
    if (take('(')) {
      x = expression(depth + 1);
      if (!take(')')) throw new IllegalArgumentException();
    } else if (pos == source.length()) {
      throw new IllegalArgumentException();
    } else if (Character.isLetter(source.charAt(pos)) || source.charAt(pos) == '_') {
      int start = pos++;
      while (pos < source.length()
          && (Character.isLetterOrDigit(source.charAt(pos)) || source.charAt(pos) == '_')) pos++;
      String name = source.substring(start, pos);
      Double variable = lookup(name);
      x =
          variable != null
              ? variable
              : switch (name) {
                case "sqrt" -> Math.sqrt(factor(depth + 1));
                case "sin" -> Math.sin(factor(depth + 1));
                case "cos" -> Math.cos(factor(depth + 1));
                case "tan" -> Math.tan(factor(depth + 1));
                default -> throw new IllegalArgumentException();
              };
    } else {
      int start = pos;
      while (pos < source.length()
          && (Character.isDigit(source.charAt(pos)) || source.charAt(pos) == '.')) pos++;
      if (pos < source.length() && (source.charAt(pos) == 'e' || source.charAt(pos) == 'E')) {
        pos++;
        if (pos < source.length() && (source.charAt(pos) == '-' || source.charAt(pos) == '+'))
          pos++;
        while (pos < source.length() && Character.isDigit(source.charAt(pos))) pos++;
      }
      x = Double.parseDouble(source.substring(start, pos));
    }
    return take('^') ? Math.pow(x, factor(depth + 1)) : x;
  }
}
