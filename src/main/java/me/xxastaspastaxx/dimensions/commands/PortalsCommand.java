package me.xxastaspastaxx.dimensions.commands;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.regex.Pattern;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalLoader;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public class PortalsCommand extends DimensionsCommand implements Listener {

  private final PortalCatalog catalog = new PortalCatalog();

  public PortalsCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand) {
    super(command, args, aliases, description, permission, adminCommand);

    Bukkit.getPluginManager().registerEvents(this, Dimensions.getInstance());
  }

  @Override
  public void execute(CommandSender sender, String[] args) {

    if (sender instanceof Player) {
      ((Player) sender).openInventory(new MainMenu().getInventory());
    } else {
      net.kyori.adventure.text.TextComponent.Builder builder =
          Component.text()
              .append(DimensionsSettings.getPrefix())
              .append(Component.text("Portals list:"));
      for (CustomPortal portal : Dimensions.getCustomPortalManager().getCustomPortals()) {
        builder
            .append(Component.newline())
            .append(Component.text("["))
            .append(
                portal.isEnabled()
                    ? Component.text("Enabled", NamedTextColor.GREEN)
                    : Component.text("Disabled", NamedTextColor.RED))
            .append(Component.text("] ", NamedTextColor.GRAY))
            .append(Component.text(portal.getPortalId()));
      }

      sender.sendMessage(builder.build());
    }
  }

  // Keep the state on the inventory, so a reload still recognizes an open menu.
  private interface Menu extends InventoryHolder {}

  private static final class MainMenu implements Menu {
    private final Inventory mainInventory =
        Bukkit.createInventory(this, 9, Component.text("Dimensions", NamedTextColor.RED));

    @Override
    public Inventory getInventory() {
      return mainInventory;
    }

    MainMenu() {
      ItemStack decor = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
      ItemMeta decorMeta = decor.getItemMeta();
      decorMeta.displayName(Component.text(" "));
      decor.setItemMeta(decorMeta);

      for (int i = 0; i < 9; i++) mainInventory.setItem(i, decor);

      ItemStack myPortals = new ItemStack(Material.PAPER);
      ItemMeta myPortalsMeta = myPortals.getItemMeta();
      myPortalsMeta.displayName(Component.text("My Portals", NamedTextColor.GOLD));
      myPortalsMeta.lore(
          Arrays.asList(Component.text("Click to view your portals", NamedTextColor.GRAY)));
      myPortals.setItemMeta(myPortalsMeta);

      mainInventory.setItem(3, myPortals);

      ItemStack browsePortals = new ItemStack(Material.CHEST);
      ItemMeta browsePortalsMeta = browsePortals.getItemMeta();
      browsePortalsMeta.displayName(Component.text("Browse Portals", NamedTextColor.BLUE));
      browsePortalsMeta.lore(
          Arrays.asList(
              Component.text("Click to browse portals online", NamedTextColor.GRAY),
              Component.text("Use Shift+Click to forcefully load portals", NamedTextColor.GRAY)));
      browsePortals.setItemMeta(browsePortalsMeta);

      mainInventory.setItem(5, browsePortals);
    }
  }

  private abstract static class Page implements Menu {
    static final int SIZE = 45;
    final int page;
    private final int lastPage;
    private final Inventory inventory;

    Page(String title, int requested, int portalCount) {
      lastPage = Math.max(0, (portalCount - 1) / SIZE);
      page = Math.clamp(requested, 0, lastPage);
      inventory =
          Bukkit.createInventory(
              this, 54, Component.text(title + " | Page " + (page + 1) + "/" + (lastPage + 1)));
    }

    @Override
    public Inventory getInventory() {
      return inventory;
    }

    int target(int slot) {
      return switch (slot) {
        case 45 -> Math.max(0, page - 1);
        case 53 -> Math.min(lastPage, page + 1);
        default -> page;
      };
    }

    final void drawNavigation() {
      ItemStack decor = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
      ItemMeta decorMeta = decor.getItemMeta();
      decorMeta.displayName(Component.text(" "));
      decor.setItemMeta(decorMeta);

      for (int i = 46; i <= 52; i++) inventory.setItem(i, decor);

      for (int slot : new int[] {45, 53}) {
        int target = target(slot);
        ItemStack button = new ItemStack(target == page ? Material.BARRIER : Material.ARROW);
        ItemMeta meta = button.getItemMeta();
        meta.displayName(
            Component.text(slot == 45 ? "Previous page" : "Next page", NamedTextColor.GOLD));
        if (target != page)
          meta.lore(
              Arrays.asList(Component.text("Go to page " + (target + 1), NamedTextColor.GRAY)));
        button.setItemMeta(meta);
        inventory.setItem(slot, button);
      }
    }
  }

  static final class LocalPage extends Page {
    private final String[] portalIds = new String[SIZE];

    LocalPage(int requested, int portalCount) {
      super("My portals", requested, portalCount);
    }
  }

  private static final class BrowsePage extends Page {
    private final List<CachedPortal> portals;

    BrowsePage(int page, List<CachedPortal> portals) {
      super("Browse portals", page, portals.size());
      this.portals = portals;
    }
  }

  private void updatePortalsMenu(Player p, int requested) {
    ArrayList<CustomPortal> portals = Dimensions.getCustomPortalManager().getCustomPortals();
    var local = new LocalPage(requested, portals.size());
    Inventory inv = local.getInventory();
    int first = local.page * LocalPage.SIZE;
    for (int i = first; i < portals.size() && i - first < LocalPage.SIZE; i++) {
      CustomPortal portal = portals.get(i);
      Material material = portal.getOutsideMaterial();
      if (!material.isItem() || material.isAir()) material = Material.STONE;
      ItemStack portalItem = new ItemStack(material);
      ItemMeta itemMeta = portalItem.getItemMeta();
      itemMeta.displayName(Component.text(portal.getPortalId(), NamedTextColor.GOLD));
      itemMeta.lore(
          Arrays.asList(
              Component.text(portal.getDisplayName(), NamedTextColor.YELLOW)
                  .decoration(TextDecoration.BOLD, true),
              Component.text("Click for more details", NamedTextColor.GRAY)));
      portalItem.setItemMeta(itemMeta);
      local.portalIds[i - first] = portal.getPortalId();
      inv.setItem(i - first, portalItem);
    }

    local.drawNavigation();
    p.openInventory(inv);
  }

  void showBrowsePage(Player p, int page, List<CachedPortal> cachedPortals) {
    if (page < 0 || page > Math.max(0, (cachedPortals.size() - 1) / Page.SIZE)) return;
    var browse = new BrowsePage(page, cachedPortals);
    Inventory inv = browse.getInventory();
    int first = page * Page.SIZE;
    for (int i = first; i < cachedPortals.size() && i - first < Page.SIZE; i++)
      inv.setItem(i - first, cachedPortals.get(i).getItemStack());
    browse.drawNavigation();
    p.openInventory(inv);
  }

  public static String readStringFromURL(String requestURL) throws IOException {
    var connection = URI.create(requestURL).toURL().openConnection();
    connection.setConnectTimeout(5000);
    connection.setReadTimeout(10000);
    try (var stream = connection.getInputStream()) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
  public void onDrag(InventoryDragEvent e) {
    Inventory top = e.getInventory();
    if (top.getHolder(false) instanceof Menu
        && e.getRawSlots().stream().anyMatch(slot -> slot >= 0 && slot < top.getSize()))
      e.setCancelled(true);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
  public void onClick(InventoryClickEvent e) {
    Inventory current = e.getInventory();
    if (!(current.getHolder(false) instanceof Menu menu)) return;
    e.setCancelled(true);
    int slot = e.getRawSlot();
    if (!(e.getWhoClicked() instanceof Player p)
        || slot < 0
        || slot >= current.getSize()
        || e.getCurrentItem() == null) return;
    // Open inventories only after the click completes, on this player's region.
    boolean shift = e.isShiftClick();
    var commands = Dimensions.getCommandManager();
    DimensionsScheduler.runEntityDelayed(
        p,
        Dimensions.getInstance(),
        () -> {
          if (commands == Dimensions.getCommandManager() && stillViewing(p, menu))
            select(p, menu, slot, shift);
        },
        null,
        1);
  }

  private boolean stillViewing(Player player, Menu menu) {
    return player.isOnline()
        && menu.getInventory().equals(player.getOpenInventory().getTopInventory())
        && ("none".equals(getPermission()) || player.hasPermission(getPermission()));
  }

  private void select(Player p, Menu menu, int slot, boolean shift) {
    if (menu instanceof MainMenu) {
      if (slot == 3) updatePortalsMenu(p, 0);
      if (slot == 5) {
        if (p.hasPermission("dimensions.forceupdatebrowser")) {
          catalog.show(
              p,
              shift,
              portals -> {
                if (stillViewing(p, menu) && p.hasPermission("dimensions.forceupdatebrowser"))
                  showBrowsePage(p, 0, portals);
              });
        } else {
          p.sendMessage(
              DimensionsSettings.getPrefix()
                  .append(
                      Component.text(
                          "You need dimensions.forceupdatebrowser to browse online portals.",
                          NamedTextColor.RED)));
        }
      }
    } else if (menu instanceof LocalPage local) {
      if (slot >= LocalPage.SIZE) {
        int target = local.target(slot);
        if (target != local.page) updatePortalsMenu(p, target);
        return;
      }
      String name = local.portalIds[slot];
      if (name == null) return;
      CustomPortal portal = Dimensions.getCustomPortalManager().getCustomPortal(name);
      if (portal != null) p.sendMessage(PortalCommand.describe(portal, null));
      else
        p.sendMessage(
            DimensionsSettings.getPrefix()
                .append(Component.text("That portal is no longer available.")));
    } else if (menu instanceof BrowsePage page) {
      if (!p.hasPermission("dimensions.forceupdatebrowser")) return;
      if (slot >= Page.SIZE) {
        int target = page.target(slot);
        if (target != page.page) showBrowsePage(p, target, page.portals);
        return;
      }
      int index = page.page * Page.SIZE + slot;
      if (index >= page.portals.size()) return;
      CachedPortal cached = page.portals.get(index);
      if (shift) {
        catalog.download(
            p,
            cached,
            entry -> {
              if (!stillViewing(p, menu) || !p.hasPermission("dimensions.forceupdatebrowser"))
                return;
              try {
                if (entry.download(p)) {
                  p.sendMessage(
                      DimensionsSettings.getPrefix()
                          .append(
                              Component.text(
                                  "Downloaded "
                                      + entry.getFile()
                                      + ".yml. Review its settings before running /dim reload.",
                                  NamedTextColor.GREEN)));
                }
              } catch (IOException error) {
                p.sendMessage(
                    DimensionsSettings.getPrefix()
                        .append(
                            Component.text("Could not save the portal file.", NamedTextColor.RED)));
                Dimensions.getInstance()
                    .getLogger()
                    .log(Level.WARNING, "Cannot save downloaded portal", error);
              }
            });
      } else {
        String link = cached.getLink();
        p.sendMessage(
            DimensionsSettings.getPrefix()
                .append(Component.text("Link to portal: ", NamedTextColor.GREEN))
                .append(
                    Component.text(link, NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.openUrl(link))));
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onClose(InventoryCloseEvent e) {
    if (e.getInventory().getHolder(false) instanceof Menu)
      catalog.cancel(e.getPlayer().getUniqueId());
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    catalog.forget(event.getPlayer().getUniqueId());
  }
}

final class CachedPortal {

  private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,15}");
  private final String id;
  private final String file;
  private final String creator;
  private final int likes;
  private final String block;
  private final String yml;

  private CachedPortal(
      String id, String file, String creator, int likes, String block, String yml) {
    this.id = id;
    this.file = file;
    this.creator = creator;
    this.likes = likes;
    this.block = block;
    this.yml = yml;
  }

  String id() {
    return id;
  }

  boolean hasContents() {
    return yml != null;
  }

  public String getFile() {
    return file;
  }

  public ItemStack getItemStack() {
    Material material = Material.matchMaterial(block);
    if (material == null || material.isAir() || !material.isItem()) material = Material.STONE;
    ItemStack item = new ItemStack(material);
    ItemMeta meta = item.getItemMeta();
    meta.displayName(Component.text(file, NamedTextColor.GOLD));
    meta.lore(
        Arrays.asList(
            new Component[] {
              Component.text("by " + creator, NamedTextColor.GOLD),
              Component.text(likes + " likes", NamedTextColor.GOLD),
              Component.empty(),
              Component.text("Click to get link to portal", NamedTextColor.GOLD),
              Component.text("Shift+Click to download portal", NamedTextColor.GOLD),
              Component.empty(),
              Component.text("portal id: " + id, NamedTextColor.GOLD)
            }));
    item.setItemMeta(meta);
    return item;
  }

  public String getLink() {
    return Dimensions.WEBSITE_URL + "/editor/?portal=" + id;
  }

  public boolean download(Player p) throws IOException {

    try {
      saveDownload(CustomPortalLoader.PORTALS_DIRECTORY, file, yml);
      return true;
    } catch (FileAlreadyExistsException e) {
      p.sendMessage(
          DimensionsSettings.getPrefix()
              .append(
                  Component.text(
                      "A portal with the same name already exists.", NamedTextColor.RED)));
      return false;
    }
  }

  static void saveDownload(File directory, String name, String contents) throws IOException {
    // A catalog entry is a single portal ID. The loader skips names containing spaces.
    if (name == null
        || name.isBlank()
        || name.startsWith(".")
        || name.getBytes(StandardCharsets.UTF_8).length > 251
        || name.chars()
            .anyMatch(
                c ->
                    Character.isWhitespace(c)
                        || Character.isISOControl(c)
                        || "/\\:\"<>|?*".indexOf(c) >= 0)) {
      throw new IOException("Invalid portal name in download");
    }
    if (contents == null || contents.isBlank()) throw new IOException("Empty portal download");

    // The loader retains .yaml in legacy IDs. Do not create a second definition for one.
    if (name.endsWith(".yaml") && Files.exists(directory.toPath().resolve(name)))
      throw new FileAlreadyExistsException(name);

    Files.writeString(
        directory.toPath().resolve(name + ".yml"),
        contents,
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE_NEW);
  }

  public static CachedPortal create(String id, HashMap<String, Object> map) {
    return fromRow(id, map);
  }

  static CachedPortal fromRow(String id, Object row) {
    if (!ID.matcher(id).matches()
        || !(row instanceof Map<?, ?> map)
        || !(map.get("file") instanceof String name)
        || name.isBlank()) return null;
    String yaml = map.get("yml") instanceof String text && !text.isBlank() ? text : null;
    if (yaml == null && (map.containsKey("yml") || !(map.get("block") instanceof String)))
      return null;
    return new CachedPortal(
        id,
        name,
        map.get("creator") instanceof String creator ? creator : "Unknown",
        map.get("likes") instanceof Number likes ? likes.intValue() : 0,
        map.get("block") instanceof String material ? material : "STONE",
        yaml);
  }
}
