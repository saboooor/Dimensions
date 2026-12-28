package me.xxastaspastaxx.dimensions.addons.customlighter.itemmanager;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

public class VanillaItemManager extends ItemManager {

  private ItemStack item;

  public VanillaItemManager(String itemSerialised) {

    YamlConfiguration loaded = new YamlConfiguration();
    try {
      loaded.loadFromString(itemSerialised);
    } catch (InvalidConfigurationException e) {
      throw new IllegalArgumentException("Invalid serialized lighter item", e);
    }
    this.item = loaded.getItemStack("item");
    if (item == null) throw new IllegalArgumentException("Missing serialized lighter item");
  }

  public VanillaItemManager(ItemStack itemStack) {
    this.item = itemStack;
  }

  public ItemStack getItem() {
    return item;
  }

  @Override
  public boolean isAccepted(ItemStack lighter) {

    if (item == null || lighter == null || lighter.getType() != item.getType()) return false;
    if (item.isSimilar(lighter)) return true;

    // Bukkit returns a metadata copy. Match a worn tool without modifying the held stack.
    if (!(item.getItemMeta() instanceof Damageable expected)
        || !(lighter.getItemMeta() instanceof Damageable actual)
        || actual.getDamage() == expected.getDamage()) return false;
    ItemStack copy = lighter.clone();
    actual.setDamage(expected.getDamage());
    return copy.setItemMeta(actual) && item.isSimilar(copy);
  }
}
