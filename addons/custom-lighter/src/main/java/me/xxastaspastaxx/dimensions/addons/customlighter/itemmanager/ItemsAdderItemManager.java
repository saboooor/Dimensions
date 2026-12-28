package me.xxastaspastaxx.dimensions.addons.customlighter.itemmanager;

import dev.lone.itemsadder.api.CustomStack;
import org.bukkit.inventory.ItemStack;

public class ItemsAdderItemManager extends ItemManager {

  private CustomStack item;

  public ItemsAdderItemManager(String string) {
    this.item = CustomStack.getInstance(string);
  }

  public CustomStack getItem() {
    return item;
  }

  @Override
  public boolean isAccepted(ItemStack lighter) {
    if (item == null || lighter == null) return false;
    CustomStack offered = CustomStack.byItemStack(lighter);
    return offered != null && item.matchNamespacedID(offered);
  }
}
