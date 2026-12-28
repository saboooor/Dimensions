package me.xxastaspastaxx.dimensions.addons.particles;

import java.io.File;
import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsDebbuger;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.completePortal.PortalEntity;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.configuration.file.YamlConfiguration;

public class ParticlePack {

  private static HashMap<String, ParticlePack> registered = new HashMap<String, ParticlePack>();
  private HashMap<CompletePortal, ArrayList<ParticleSaved>> ready =
      new HashMap<CompletePortal, ArrayList<ParticleSaved>>();

  private final HashMap<String, ParticleScript> scripts = new HashMap<>();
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

  public static ArrayList<ParticlePack> load(List<String> stringList) {
    ArrayList<ParticlePack> res = new ArrayList<ParticlePack>();
    for (String s : stringList) {
      if (registered.containsKey(s)) {
        res.add(registered.get(s));
      } else {
        ParticlePack pack = new ParticlePack(s);
        res.add(pack);
      }
    }
    return res;
  }

  public void runPortal(CompletePortal complete, Location loc) {
    if (scripts.containsKey("portal"))
      DimensionsScheduler.runAsync(
          Dimensions.getInstance(),
          new Runnable() {
            public void run() {
              ParticlePack.this.run("portal", complete, loc);
            }
          });
  }

  public void runTile(CompletePortal complete, Location loc) {
    if (scripts.containsKey("tile"))
      DimensionsScheduler.runAsync(
          Dimensions.getInstance(),
          new Runnable() {
            public void run() {
              ParticlePack.this.run("tile", complete, loc);
            }
          });
  }

  public void run(String parent, CompletePortal complete, Location loc) {
    ParticleScript script = scripts.get(parent);
    if (script == null || ready.get(complete) == null) return;
    HashMap<String, Double> tempVars = new HashMap<>();

    tempVars.put("locX", loc.getX());
    tempVars.put("locY", loc.getY());
    tempVars.put("locZ", loc.getZ());
    tempVars.put("portalHeight", (double) complete.getPortalGeometry().getPortalHeight());
    tempVars.put("portalWidth", (double) complete.getPortalGeometry().getPortalWidth());

    if (!script.run(
            this,
            tempVars,
            () -> ready.containsKey(complete),
            line -> {
              if (line.startsWith("play ")) playParticle(complete, loc, line, tempVars);
              else assign(line, tempVars);
            })
        && reportedLimit.compareAndSet(false, true)) {
      Dimensions.getInstance()
          .getLogger()
          .warning(
              "Stopped particle pack "
                  + name
                  + " after "
                  + ParticleScript.MAX_STEPS
                  + " steps. Check its loop conditions.");
    }
  }

  private void playParticle(
      CompletePortal complete, Location loc, String st, HashMap<String, Double> tempVars) {
    String[] spl = st.split(" ");

    if (ready.get(complete) == null) return;
    if (st.contains("DustOptions")) {
      String[] particlesColorString =
          spl[9].replace("DustOptions(Color(", "").replace(")", "").replaceAll(" ", "").split(",");
      Color color =
          Color.fromBGR(
              (int) eval(particlesColorString[2], tempVars),
              (int) eval(particlesColorString[1], tempVars),
              (int) eval(particlesColorString[0], tempVars));

      ready
          .get(complete)
          .add(
              new ParticleSaved(
                  Particle.valueOf(spl[1]),
                  eval(spl[2], tempVars),
                  eval(spl[3], tempVars),
                  eval(spl[4], tempVars),
                  (int) eval(spl[5], tempVars),
                  eval(spl[6], tempVars),
                  eval(spl[7], tempVars),
                  eval(spl[8], tempVars),
                  new Particle.DustOptions(color, 2),
                  loc.getWorld()));
    } else {
      ready
          .get(complete)
          .add(
              new ParticleSaved(
                  Particle.valueOf(spl[1]),
                  eval(spl[2], tempVars),
                  eval(spl[3], tempVars),
                  eval(spl[4], tempVars),
                  (int) eval(spl[5], tempVars),
                  eval(spl[6], tempVars),
                  eval(spl[7], tempVars),
                  eval(spl[8], tempVars),
                  null,
                  loc.getWorld()));
    }
  }

  public static ParticlePack get(String s) {
    if (registered.containsKey(s)) return registered.get(s);
    else return new ParticlePack(s);
  }

  public void begin(CompletePortal complete) {
    if (!complete.isActive()) return;

    if (!ready.containsKey(complete)) {
      ready.put(complete, new ArrayList<ParticleSaved>());
      try {
        runPortal(complete, complete.getCenter());

        for (PortalEntity en : complete.getPortalEntities()) {
          runTile(complete, en.getLocation());
        }
      } catch (NullPointerException e) {
        ready.remove(complete);
      }
    }
    try {

      ready.get(complete).forEach(par -> par.play());
    } catch (ConcurrentModificationException e) {
      ready.remove(complete);
    }
  }

  public void remove(CompletePortal complete) {
    ready.remove(complete);
  }

  public static void unloadAll() {
    registered.clear();
  }
}
