package me.xxastaspastaxx.dimensions.addons.pastedportals;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblock;
import com.iridium.iridiumskyblock.IridiumSkyblock;
import com.sk89q.worldedit.bukkit.WorldEditPlugin;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock.PastedBentoBox;
import me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock.PastedIridium;
import me.xxastaspastaxx.dimensions.addons.pastedportals.skyblock.PastedSuperiorSkyblock;
import me.xxastaspastaxx.dimensions.addons.pastedportals.worldedit.WorldEditPasting;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkPopulateEvent;
import org.bukkit.plugin.Plugin;
import world.bentobox.bentobox.BentoBox;

public class DimensionsPastedPortalsAddon extends DimensionsAddon implements Listener {

  private Plugin pl;
  private Runnable unregisterWorldEdit;

  private boolean onWorldGeneration = false;

  public DimensionsPastedPortalsAddon() {
    super(
        "DimensionsPastedPortalsAddon",
        "4.0.0",
        "Auto ignite pasted portals",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void onEnable(Dimensions main) {
    this.pl = main;

    if (DimensionsSettings.getConfig().getBoolean("PastedPortals.WorldEdit", false)) {
      Plugin worldEdit = Bukkit.getPluginManager().getPlugin("WorldEdit");
      if (worldEdit != null && worldEdit instanceof WorldEditPlugin) {
        unregisterWorldEdit = new WorldEditPasting()::close;
      }
    }

    if (DimensionsSettings.getConfig().getBoolean("PastedPortals.Skyblock", false)) {
      Plugin bentoBox = Bukkit.getPluginManager().getPlugin("BentoBox");
      if (bentoBox != null && bentoBox instanceof BentoBox) {
        new PastedBentoBox(this);
      }

      Plugin iridiumSkyblock = Bukkit.getPluginManager().getPlugin("IridiumSkyblock");
      if (iridiumSkyblock != null && iridiumSkyblock instanceof IridiumSkyblock) {
        new PastedIridium(this);
      }
      Plugin superiorSkyblock = Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2");
      if (superiorSkyblock != null && superiorSkyblock instanceof SuperiorSkyblock) {
        new PastedSuperiorSkyblock(this);
      }
    }

    onWorldGeneration =
        DimensionsSettings.getConfig().getBoolean("PastedPortals.OnWorldGeneration", false);

    Bukkit.getServer().getPluginManager().registerEvents(this, pl);
  }

  @Override
  public void onDisable() {
    if (unregisterWorldEdit != null) {
      unregisterWorldEdit.run();
      unregisterWorldEdit = null;
    }
  }

  public Plugin getPlugin() {
    return pl;
  }

  @EventHandler
  public void onChunkPopulate(ChunkPopulateEvent e) {
    if (!onWorldGeneration) return;
    Chunk chunk = e.getChunk();
    PortalSignScanner.scanChunk(pl, chunk.getWorld(), chunk.getX(), chunk.getZ(), block -> true);
  }
}
