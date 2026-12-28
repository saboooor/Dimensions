package me.xxastaspastaxx.dimensions.addons.worldguardflags;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.flags.registry.FlagConflictException;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public class WorldGuardFlags {

  public static WorldGuardPlatform worldGuard;
  public static boolean enabled = false;

  public static StateFlag IgniteCustomPortal;
  public static StateFlag UseCustomPortal;
  public static StateFlag DestroyCustomPortal;

  public WorldGuardFlags() {
    FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
    IgniteCustomPortal = register(registry, "ignite-custom-portal");
    UseCustomPortal = register(registry, "use-custom-portal");
    DestroyCustomPortal = register(registry, "destroy-custom-portal");
    enabled = true;
  }

  private static StateFlag register(FlagRegistry registry, String name) {
    Flag<?> existing = registry.get(name);
    if (existing == null) {
      StateFlag flag = new StateFlag(name, true);
      try {
        registry.register(flag);
        return flag;
      } catch (FlagConflictException conflict) {
        existing = registry.get(name);
        if (existing == null) throw conflict;
      }
    }
    if (existing instanceof StateFlag state) return state;

    java.util.logging.Logger.getLogger(WorldGuardFlags.class.getName())
        .warning(
            "Cannot check "
                + name
                + " because another plugin registered it with an incompatible type.");
    return null;
  }

  public void enablePlatform() {
    worldGuard = WorldGuard.getInstance().getPlatform();
    if (worldGuard == null) throw new IllegalStateException("WorldGuard platform is unavailable");
    enabled = true;
  }

  public boolean testState(Player p, Location loc, Object flag) {
    if (!enabled || !(flag instanceof StateFlag) || worldGuard == null) return true;

    RegionContainer container = worldGuard.getRegionContainer();
    RegionQuery query = container.createQuery();
    ApplicableRegionSet set = query.getApplicableRegions(BukkitAdapter.adapt(loc));

    LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(p);
    State ignite = set.queryValue(localPlayer, (StateFlag) flag);

    return ignite == State.ALLOW
        || worldGuard.getSessionManager().hasBypass(localPlayer, localPlayer.getWorld());
  }
}
