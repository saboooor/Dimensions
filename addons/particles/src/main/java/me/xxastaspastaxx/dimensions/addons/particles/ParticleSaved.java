package me.xxastaspastaxx.dimensions.addons.particles;

import java.util.Locale;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;
import org.bukkit.Axis;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.World;

public class ParticleSaved {

  private static final Pattern SEPARATOR = Pattern.compile("\\s+");
  private static final Pattern DUST_OPTIONS =
      Pattern.compile("DustOptions\\(\\s*Color\\(([^,]+),([^,]+),([^,]+)\\)\\s*,([^,]+)\\)");

  static ParticleSaved parse(
      String line, ParticlePack.Origin origin, Axis normal, ToDoubleFunction<String> evaluate) {
    String[] fields = SEPARATOR.split(line.trim(), 10);
    if (origin.world() == null || fields.length < 9) return null;
    boolean local = fields[0].equals("playLocal");
    if (!local && !fields[0].equals("play")) return null;
    String name = fields[1].toUpperCase(Locale.ROOT);
    Particle particle;
    try {
      particle =
          Particle.valueOf(
              switch (name) {
                case "REDSTONE" -> "DUST";
                case "SMOKE_LARGE" -> "LARGE_SMOKE";
                default -> name;
              });
    } catch (IllegalArgumentException unknown) {
      return null;
    }

    DustOptions dust = null;
    if (particle.getDataType() == DustOptions.class) {
      if (fields.length == 9) {
        dust = new DustOptions(Color.RED, 1);
      } else {
        var match = DUST_OPTIONS.matcher(fields[9]);
        if (!match.matches()) return null;
        double r = evaluate.applyAsDouble(match.group(1));
        double g = evaluate.applyAsDouble(match.group(2));
        double b = evaluate.applyAsDouble(match.group(3));
        float size = (float) evaluate.applyAsDouble(match.group(4));
        if (!channel(r) || !channel(g) || !channel(b) || !Float.isFinite(size) || size <= 0)
          return null;
        dust = new DustOptions(Color.fromRGB((int) r, (int) g, (int) b), size);
      }
    } else if (fields.length != 9 || particle.getDataType() != Void.class) {
      // Other particle data types (for example block or item data) need additional arguments.
      return null;
    }

    double[] values = new double[7];
    for (int i = 0; i < values.length; i++) {
      values[i] = evaluate.applyAsDouble(fields[i + 2]);
      if (!Double.isFinite(values[i]) || values[i] == Double.MAX_VALUE) return null;
    }
    if (values[3] < 0 || values[3] > Integer.MAX_VALUE) return null;
    if (local) {
      // Rotate the point about the portal center or tile. Spread stays in Bukkit world axes.
      double right = values[0], up = values[1], depth = values[2];
      values[0] = origin.x() + (normal == Axis.X ? -depth : right);
      values[1] = origin.y() + (normal == Axis.Y ? depth : up);
      values[2] =
          origin.z()
              + switch (normal) {
                case X -> right;
                case Y -> -up;
                case Z -> depth;
              };
      for (int i = 0; i < 3; i++) if (!Double.isFinite(values[i])) return null;
    }
    return new ParticleSaved(
        particle,
        values[0],
        values[1],
        values[2],
        (int) values[3],
        values[4],
        values[5],
        values[6],
        dust,
        origin.world());
  }

  private static boolean channel(double color) {
    return color >= 0 && color <= 255;
  }

  Particle valueOf;
  double eval;
  double eval2;
  double eval3;
  int eval4;
  double eval5;
  double eval6;
  double eval7;
  DustOptions dustOptions;
  World world;

  public ParticleSaved(
      Particle valueOf,
      double eval,
      double eval2,
      double eval3,
      int eval4,
      double eval5,
      double eval6,
      double eval7,
      DustOptions dustOptions,
      World world) {
    super();
    this.valueOf = valueOf;
    this.eval = eval;
    this.eval2 = eval2;
    this.eval3 = eval3;
    this.eval4 = eval4;
    this.eval5 = eval5;
    this.eval6 = eval6;
    this.eval7 = eval7;
    this.dustOptions = dustOptions;
    this.world = world;
  }

  public void play() {
    world.spawnParticle(valueOf, eval, eval2, eval3, eval4, eval5, eval6, eval7, dustOptions);
  }
}
