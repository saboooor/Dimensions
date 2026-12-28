package me.xxastaspastaxx.dimensions.addons.portalsounds;

import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddonPriority;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import org.bukkit.configuration.file.YamlConfiguration;

public class DimensionsPortalSounds extends DimensionsAddon {

  public DimensionsPortalSounds() {
    super(
        "DimensionsPortalSoundsAddon",
        "4.0.2",
        "Customize portal sounds",
        DimensionsAddonPriority.NORMAL);
  }

  @Override
  public void registerPortal(YamlConfiguration portalConfig, CustomPortal portal) {
    String prefix = "Addon.PortalSounds.";
    setOption(portal, "igniteSound", portalConfig.getString(prefix + "Ignite"));
    setOption(portal, "travelSound", portalConfig.getString(prefix + "Travel"));
    setOption(portal, "ambientSound", portalConfig.getString(prefix + "Ambient"));
    setOption(portal, "breakSound", portalConfig.getString(prefix + "Break"));
    setOption(
        portal, "ambientSoundFrequency", frequency(portalConfig.get(prefix + "AmbientFrequency")));
  }

  /** Do not turn a quoted zero or a large YAML number into a repeating task. */
  private static int frequency(Object value) {
    if (value == null) return 80;
    if (value instanceof Number n && n.doubleValue() == n.intValue())
      return Math.max(0, n.intValue());
    if (value instanceof String text) {
      try {
        return Math.max(0, Integer.parseInt(text.trim()));
      } catch (NumberFormatException ignored) {
        return 0;
      }
    }
    return 0;
  }
}
