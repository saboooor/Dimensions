package me.xxastaspastaxx.dimensions.addons.patreoncosmetics;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.addons.patreoncosmetics.cosmetics.CosmeticEffect;
import me.xxastaspastaxx.dimensions.completePortal.CompletePortal;
import me.xxastaspastaxx.dimensions.events.CustomPortalBreakEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalIgniteEvent;
import me.xxastaspastaxx.dimensions.events.CustomPortalUseEvent;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class DimensionsPatreonCosmetics extends DimensionsAddon implements Listener {

  private Dimensions pl;
  private final ConcurrentHashMap<CompletePortal, ScheduledTask> tasks = new ConcurrentHashMap<>();
  private final CosmeticSessions sessions = new CosmeticSessions();

  private UUID localUUID;
  private HashMap<String, CosmeticEffect> localCosmeticsMap;

  public DimensionsPatreonCosmetics() {
    super("PatreonCosmetics", "1.0.0", "Cosmetics for Patrons", DimensionsAddonPriority.NORMAL);
  }

  @Override
  public boolean onLoad(Dimensions pl) {
    this.pl = pl;
    return true;
  }

  @Override
  public void onEnable(Dimensions pl) {
    this.pl = pl;

    String tmp = DimensionsSettings.getConfig().getString("CosmeticsAddon.PlayerUUID", "");
    localUUID = tmp.isEmpty() ? null : UUID.fromString(tmp);

    localCosmeticsMap = new HashMap<String, CosmeticEffect>();
    localCosmeticsMap.put(
        "postIgnitePortal",
        CosmeticEffect.valueOf(
            DimensionsSettings.getConfig().getString("CosmeticsAddon.IgnitePortal", "NOTHING")));
    localCosmeticsMap.put(
        "postDestroyPortal",
        CosmeticEffect.valueOf(
            DimensionsSettings.getConfig().getString("CosmeticsAddon.DestroyPortal", "NOTHING")));
    localCosmeticsMap.put(
        "postUsePortal",
        CosmeticEffect.valueOf(
            DimensionsSettings.getConfig().getString("CosmeticsAddon.UsePortal", "NOTHING")));
    localCosmeticsMap.put(
        "onPortalTick",
        CosmeticEffect.valueOf(
            DimensionsSettings.getConfig().getString("CosmeticsAddon.PortalTick", "NOTHING")));

    for (Player player : Bukkit.getOnlinePlayers()) {
      verifyPlayer(player.getUniqueId());
    }

    Dimensions.getCommandManager()
        .registerCommand(
            new PatreonCommand(
                "patreon",
                "[player]",
                new String[0],
                "Check active portal cosmetics for yourself or another player",
                "none",
                false,
                this));
    Dimensions.getCommandManager()
        .registerCommand(
            new PatreonDisableCommand(
                "disablePatreon",
                "",
                new String[0],
                "Disable your patreon effects for this session",
                "none",
                false,
                this));

    Bukkit.getServer().getPluginManager().registerEvents(this, pl);
  }

  @Override
  public void onDisable() {
    sessions.clear();
    tasks.values().forEach(DimensionsScheduler::cancel);
    tasks.clear();
  }

  public HashMap<UUID, HashMap<String, CosmeticEffect>> getUsers() {
    return sessions.users();
  }

  HashMap<String, CosmeticEffect> effectsFor(UUID player) {
    return sessions.effectsFor(player);
  }

  void disableEffects(UUID player) {
    sessions.end(player);
  }

  private boolean play(CompletePortal portal, Entity entity, String event) {
    if (!(entity instanceof Player player)) return false;
    var effects = effectsFor(player.getUniqueId());
    var effect = effects == null ? null : effects.get(event);
    if (effect == null || effect == CosmeticEffect.NOTHING) return false;
    effect.play(portal, player);
    return true;
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postIgnitePortal(CustomPortalIgniteEvent e) {

    CompletePortal complete = e.getCompletePortal();
    ScheduledTask task =
        DimensionsScheduler.runAtFixedRate(
            pl,
            complete.getCenter(),
            new Runnable() {

              @Override
              public void run() {

                for (Entity entity :
                    complete.getWorld().getNearbyEntities(complete.getCenter(), 16, 16, 16)) {
                  if (play(complete, entity, "onPortalTick")) break;
                }
              }
            },
            1,
            20);
    DimensionsScheduler.cancel(tasks.put(complete, task));

    play(e.getCompletePortal(), e.getEntity(), "postIgnitePortal");
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postDestroyPortal(CustomPortalBreakEvent e) {
    DimensionsScheduler.cancel(tasks.remove(e.getCompletePortal()));

    play(e.getCompletePortal(), e.getDestroyer(), "postDestroyPortal");
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void postUsePortal(CustomPortalUseEvent e) {
    play(e.getCompletePortal(), e.getEntity(), "postUsePortal");
  }

  @EventHandler
  public void onPlayerJoin(PlayerJoinEvent e) {
    verifyPlayer(e.getPlayer().getUniqueId());
  }

  @EventHandler
  public void onPlayerQuit(PlayerQuitEvent e) {
    disableEffects(e.getPlayer().getUniqueId());
  }

  private void verifyPlayer(UUID player) {
    Object request = sessions.begin(player, player.equals(localUUID) ? localCosmeticsMap : null);
    if (request == null) return;
    DimensionsScheduler.runAsync(
        pl,
        () -> {
          HashMap<String, CosmeticEffect> effects = null;
          try {
            effects = loadEffects(player);
          } catch (IOException | RuntimeException error) {
            pl.getLogger().warning("Could not load portal cosmetics: " + error.getMessage());
          } finally {
            sessions.complete(player, request, effects);
          }
        });
  }

  private static HashMap<String, CosmeticEffect> loadEffects(UUID player) throws IOException {
    String url =
        Dimensions.WEBSITE_URL
            + "/api/userData.php/?ingameCosmetics="
            + player.toString().replace("-", "");
    var http = (HttpURLConnection) URI.create(url).toURL().openConnection();
    http.setConnectTimeout(5000);
    http.setReadTimeout(10000);
    try (var reader = new InputStreamReader(http.getInputStream(), StandardCharsets.UTF_8)) {
      return parseEffects(reader);
    } finally {
      http.disconnect();
    }
  }

  static HashMap<String, CosmeticEffect> parseEffects(Reader reader) throws IOException {
    // The site checks grants per event and returns NOTHING for every slot of an unlinked account.
    HashMap<String, String> names =
        new Gson().fromJson(reader, new TypeToken<HashMap<String, String>>() {}.getType());
    var effects = new HashMap<String, CosmeticEffect>();
    for (String event :
        new String[] {"postIgnitePortal", "postDestroyPortal", "postUsePortal", "onPortalTick"}) {
      if (names == null || names.get(event) == null)
        throw new IOException("Incomplete cosmetic preferences");
      CosmeticEffect effect = CosmeticEffect.valueOf(names.get(event));
      if (effect != CosmeticEffect.NOTHING) effects.put(event, effect);
    }
    return effects;
  }
}
