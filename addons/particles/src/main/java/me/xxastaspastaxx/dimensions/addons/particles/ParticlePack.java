package me.xxastaspastaxx.dimensions.addons.particles;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsDebbuger;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntity;
import org.bukkit.Axis;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;

public class ParticlePack {

  private static final ConcurrentHashMap<String, ParticlePack> registered =
      new ConcurrentHashMap<>();
  private final ConcurrentHashMap<CompletePortal, Frame> frames = new ConcurrentHashMap<>();

  // Identity distinguishes a removed portal's work from a new ignition of the same object.
  private static final class Frame {
    volatile List<ParticleSaved> particles;

    private List<ParticleSaved> pending;

    synchronized void publish(List<ParticleSaved> batch) {
      if (pending != null) {
        batch.addAll(pending);
        pending = null;
      }
      particles = List.copyOf(batch);
    }

    synchronized void append(List<ParticleSaved> additions) {
      if (particles == null) {
        if (pending == null) pending = new ArrayList<>();
        pending.addAll(additions);
      } else if (!additions.isEmpty()) {
        var merged = new ArrayList<>(particles);
        merged.addAll(additions);
        particles = List.copyOf(merged);
      }
    }
  }

  record Origin(World world, double x, double y, double z) {
    Origin(Location location) {
      this(location.getWorld(), location.getX(), location.getY(), location.getZ());
    }
  }

  private final HashMap<String, ParticleScript> scripts = new HashMap<>();
  private final AtomicBoolean reportedInvalid = new AtomicBoolean();
  private final AtomicBoolean reportedLimit = new AtomicBoolean();
  final ConcurrentHashMap<String, Double> vars = new ConcurrentHashMap<>();
  private final String name;

  public ParticlePack(String file) {
    this(
        file,
        YamlConfiguration.loadConfiguration(
            new File("./plugins/Dimensions/ParticlePacks/" + file + ".yml")));
    registered.put(file, this);
  }

  ParticlePack(String name, YamlConfiguration config) {
    this.name = name;
    for (String line : config.getStringList("start")) assign(line.trim(), null);
    double frequency = vars.getOrDefault("frequency", 20d);
    if (frequency < 1 || frequency > Integer.MAX_VALUE) frequency = 20;
    vars.put("frequency", frequency);
    for (String section : config.getKeys(false)) {
      var block = config.getConfigurationSection(section);
      if (block == null) continue;
      var script = new ParticleScript(block);
      if (!script.isEmpty()) scripts.put(section, script);
    }
  }

  private void assign(String line, HashMap<String, Double> locals) {
    if (line.startsWith("debug ")) {
      DimensionsDebbuger.HIGH.print(replaceVars(line.substring(6), locals));
      return;
    }
    int split = line.indexOf('=');
    if (split < 1) return;
    String key = line.substring(0, split).trim();
    boolean global = key.startsWith("global.");
    if (global) key = key.substring(7);
    if (key.isBlank()) return;
    double value = eval(line.substring(split + 1), locals);
    if (value == Double.MAX_VALUE) return;
    if (global || locals == null) vars.put(key, value);
    else locals.put(key, value);
  }

  public double eval(final String st, HashMap<String, Double> tempVars) {
    return new ParticleExpression(st, tempVars, vars).evaluate();
  }

  public String replaceVars(String str, HashMap<String, Double> tempVars) {
    return new ParticleExpression(str, tempVars, vars).substitute();
  }

  public static ArrayList<ParticlePack> load(List<String> names) {
    var result = new ArrayList<ParticlePack>();
    for (String file : names) result.add(get(file));
    return result;
  }

  public static synchronized ParticlePack get(String file) {
    ParticlePack pack = registered.get(file);
    return pack != null ? pack : new ParticlePack(file);
  }

  boolean hasEffects() {
    return scripts.containsKey("portal") || scripts.containsKey("tile");
  }

  int frequency() {
    return Math.max(1, vars.get("frequency").intValue());
  }

  public void runPortal(CompletePortal complete, Location loc) {
    append("portal", complete, loc, true);
  }

  public void runTile(CompletePortal complete, Location loc) {
    append("tile", complete, loc, true);
  }

  public void run(String parent, CompletePortal complete, Location loc) {
    append(parent, complete, loc, false);
  }

  private void append(String section, CompletePortal portal, Location loc, boolean async) {
    Frame frame = frames.get(portal);
    if (frame == null || !scripts.containsKey(section)) return;
    var batch = new Batch(portal, () -> frames.get(portal) == frame);
    var origin = new Origin(loc);
    Runnable add =
        () -> {
          if (batch.run(section, origin)) frame.append(batch.particles);
        };
    if (async) DimensionsScheduler.runAsync(Dimensions.getInstance(), add);
    else add.run();
  }

  /** One worker owns the mutable list. Only an immutable snapshot reaches the region thread. */
  private final class Batch {
    final int width;
    final int height;
    final Axis normal;
    final ParticleScript.Budget budget;
    final List<ParticleSaved> particles = new ArrayList<>();

    Batch(CompletePortal portal, BooleanSupplier active) {
      var geometry = portal.getPortalGeometry();
      width = geometry.getPortalWidth();
      height = geometry.getPortalHeight();
      normal = height == 0 ? Axis.Y : geometry.iszAxis() ? Axis.X : Axis.Z;
      budget = new ParticleScript.Budget(active);
    }

    boolean run(String section, Origin origin) {
      if (!budget.active.getAsBoolean() || Thread.currentThread().isInterrupted()) return false;
      ParticleScript script = scripts.get(section);
      if (script == null) return true;
      HashMap<String, Double> locals = new HashMap<>();
      locals.put("locX", origin.x());
      locals.put("locY", origin.y());
      locals.put("locZ", origin.z());
      locals.put("portalHeight", (double) height);
      locals.put("portalWidth", (double) width);

      boolean finished =
          script.run(
              ParticlePack.this,
              locals,
              budget,
              line -> {
                if (!line.startsWith("play ")
                    && !line.startsWith("play\t")
                    && !line.startsWith("playLocal ")
                    && !line.startsWith("playLocal\t")) {
                  assign(line, locals);
                  return;
                }
                ParticleSaved particle =
                    ParticleSaved.parse(
                        line, origin, normal, expression -> eval(expression, locals));
                if (particle != null) particles.add(particle);
                else if (reportedInvalid.compareAndSet(false, true))
                  Dimensions.getInstance()
                      .getLogger()
                      .warning("Ignoring invalid particle command in " + name + ": " + line);
              });
      if (!finished && reportedLimit.compareAndSet(false, true))
        Dimensions.getInstance()
            .getLogger()
            .warning(
                "Stopped particle pack "
                    + name
                    + " after "
                    + ParticleScript.MAX_STEPS
                    + " steps. Check its loop conditions.");
      return finished && budget.active.getAsBoolean() && !Thread.currentThread().isInterrupted();
    }
  }

  public void begin(CompletePortal complete) {
    if (scripts.isEmpty() || !complete.isActive()) return;
    Frame current = frames.get(complete);
    if (current != null) {
      List<ParticleSaved> particles = current.particles;
      if (particles != null) particles.forEach(ParticleSaved::play);
      return;
    }
    Frame frame = new Frame();
    if (frames.putIfAbsent(complete, frame) != null) return;
    prepare(complete, frame, () -> frames.get(complete) == frame);
  }

  /**
   * Play once on the portal's region, without retaining a repeating frame. The cancellation check
   * may also run on a worker for tile effects and loops, so it must be thread safe.
   */
  public void playOnce(CompletePortal portal, BooleanSupplier active) {
    if (!active.getAsBoolean() || scripts.isEmpty() || !portal.isActive()) return;
    ParticleScript script = scripts.get("portal");
    if (!scripts.containsKey("tile") && script != null && script.isShortBurst()) {
      var batch = new Batch(portal, active);
      if (batch.run("portal", new Origin(portal.getCenter())))
        batch.particles.forEach(ParticleSaved::play);
      return;
    }
    prepare(portal, new Frame(), active);
  }

  private void prepare(CompletePortal complete, Frame frame, BooleanSupplier active) {
    try {
      var plugin = Dimensions.getInstance();
      Location center = complete.getCenter().clone();
      var origin = new Origin(center);
      var batch = new Batch(complete, active);
      var tiles = new ArrayList<Origin>();
      if (scripts.containsKey("tile"))
        for (PortalEntity tile : complete.getPortalEntities())
          tiles.add(new Origin(tile.getLocation()));

      DimensionsScheduler.runAsync(
          plugin,
          () -> {
            try {
              boolean finished = batch.run("portal", origin);
              for (Origin tile : tiles) {
                if (!finished) break;
                finished = batch.run("tile", tile);
              }
              if (!active.getAsBoolean()) return;
              if (!finished) {
                // Avoid caching or rendering a partial effect after reaching the work limit.
                frame.publish(new ArrayList<>());
                return;
              }
              DimensionsScheduler.run(
                  plugin,
                  center,
                  () -> {
                    if (!active.getAsBoolean()) return;
                    frame.publish(batch.particles);
                    if (complete.isActive()) frame.particles.forEach(ParticleSaved::play);
                  });
            } catch (RuntimeException error) {
              frames.remove(complete, frame);
              throw error;
            }
          });
    } catch (RuntimeException error) {
      frames.remove(complete, frame);
      throw error;
    }
  }

  public void remove(CompletePortal complete) {
    frames.remove(complete);
  }

  public static synchronized void unloadAll() {
    registered.values().forEach(pack -> pack.frames.clear());
    registered.clear();
  }
}
