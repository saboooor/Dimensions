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
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.DimensionsScheduler;
import me.xxastaspastaxx.dimensions.customportal.CustomPortal;
import me.xxastaspastaxx.dimensions.customportal.CustomPortalLoader;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public class PortalsCommand extends DimensionsCommand implements Listener {

  private Inventory mainInventory;
  private HashMap<Player, Inventory> portalsInventory = new HashMap<Player, Inventory>();

  private record BrowsePage(Inventory inventory, int page, List<CachedPortal> portals) {}

  private final ConcurrentHashMap<Player, BrowsePage> browseInventory = new ConcurrentHashMap<>();
  private final PortalCatalog catalog = new PortalCatalog();

  public PortalsCommand(
      String command,
      String args,
      String[] aliases,
      String description,
      String permission,
      boolean adminCommand) {
    super(command, args, aliases, description, permission, adminCommand);

    setupMenu();

    Bukkit.getPluginManager().registerEvents(this, Dimensions.getInstance());
  }

  @Override
  public void execute(CommandSender sender, String[] args) {

    if (sender instanceof Player) {
      ((Player) sender).openInventory(mainInventory);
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

  private void setupMenu() {

    mainInventory =
        Bukkit.createInventory(null, 9, Component.text("Dimensions", NamedTextColor.RED));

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

  static final class LocalPage implements InventoryHolder {
    static final int SIZE = 45;
    private final int page;
    private final int lastPage;
    private final Inventory inventory;

    LocalPage(int requested, int portalCount) {
      lastPage = Math.max(0, (portalCount - 1) / SIZE);
      page = Math.clamp(requested, 0, lastPage);
      inventory =
          Bukkit.createInventory(
              this, 54, Component.text("My portals | Page " + (page + 1) + "/" + (lastPage + 1)));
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
  }

  private void updatePortalsMenu(Player p, int requested) {
    ArrayList<CustomPortal> portals = Dimensions.getCustomPortalManager().getCustomPortals();
    var local = new LocalPage(requested, portals.size());
    Inventory inv = local.getInventory();
    int first = local.page * LocalPage.SIZE;
    for (int i = first; i < portals.size() && i - first < LocalPage.SIZE; i++) {
      CustomPortal portal = portals.get(i);
      ItemStack portalItem = new ItemStack(portal.getOutsideMaterial());
      ItemMeta itemMeta = portalItem.getItemMeta();
      itemMeta.displayName(Component.text(portal.getPortalId(), NamedTextColor.GOLD));
      itemMeta.lore(
          Arrays.asList(
              Component.text(portal.getDisplayName(), NamedTextColor.YELLOW)
                  .decoration(TextDecoration.BOLD, true),
              Component.text("Click for more details", NamedTextColor.GRAY)));
      portalItem.setItemMeta(itemMeta);
      inv.addItem(portalItem);
    }

    ItemStack decor = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
    ItemMeta decorMeta = decor.getItemMeta();
    decorMeta.displayName(Component.text(" "));
    decor.setItemMeta(decorMeta);

    for (int i = 46; i <= 52; i++) inv.setItem(i, decor);

    for (int slot : new int[] {45, 53}) {
      int target = local.target(slot);
      ItemStack button = new ItemStack(target == local.page ? Material.BARRIER : Material.ARROW);
      ItemMeta meta = button.getItemMeta();
      meta.displayName(
          Component.text(slot == 45 ? "Previous page" : "Next page", NamedTextColor.GOLD));
      if (target != local.page)
        meta.lore(Arrays.asList(Component.text("Go to page " + (target + 1), NamedTextColor.GRAY)));
      button.setItemMeta(meta);
      inv.setItem(slot, button);
    }

    portalsInventory.put(p, inv);
    p.openInventory(inv);
  }

  void showBrowsePage(Player p, int page, List<CachedPortal> cachedPortals) {
    int pages = Math.max(1, (cachedPortals.size() + 44) / 45);
    if (page < 0 || page >= pages) return;
    Inventory inv =
        Bukkit.createInventory(
            null, 54, Component.text("Browse portals | Page " + (page + 1) + "/" + pages));

    for (int i = page * 45; i < (page + 1) * 45; i++) {
      if (i >= cachedPortals.size()) break;
      CachedPortal portal = cachedPortals.get(i);
      inv.setItem(i - page * 45, portal.getItemStack());
    }

    ItemStack decor = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
    ItemMeta decorMeta = decor.getItemMeta();
    decorMeta.displayName(Component.text(" "));
    decor.setItemMeta(decorMeta);

    for (int i = 46; i <= 52; i++) inv.setItem(i, decor);

    ItemStack goBack = new ItemStack(page == 0 ? Material.BARRIER : Material.ARROW);
    ItemMeta goBackMeta = goBack.getItemMeta();
    goBackMeta.displayName(Component.text("Previous page", NamedTextColor.GOLD));
    goBackMeta.lore(
        Arrays.asList(
            Component.text("Go to page " + ((int) Math.max(1, page)), NamedTextColor.GRAY)));
    goBack.setItemMeta(goBackMeta);
    inv.setItem(45, goBack);

    ItemStack goMprosta =
        new ItemStack((page + 1) * 45 >= cachedPortals.size() ? Material.BARRIER : Material.ARROW);
    ItemMeta goMprostaMeta = goMprosta.getItemMeta();
    goMprostaMeta.displayName(Component.text("Next page", NamedTextColor.GOLD));
    goMprostaMeta.lore(Arrays.asList(Component.text("Go to page " + Math.min(pages, page + 2))));
    goMprosta.setItemMeta(goMprostaMeta);
    inv.setItem(53, goMprosta);

    p.openInventory(inv);
    browseInventory.put(p, new BrowsePage(inv, page, cachedPortals));
  }

  public static String readStringFromURL(String requestURL) throws IOException {
    var connection = URI.create(requestURL).toURL().openConnection();
    connection.setConnectTimeout(5000);
    connection.setReadTimeout(10000);
    try (var stream = connection.getInputStream()) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void onClick(InventoryClickEvent e) {
    if (e.getCurrentItem() == null
        || e.getInventory() == null
        || !(e.getWhoClicked() instanceof Player)) return;
    ItemStack item = e.getCurrentItem();
    Player p = (Player) e.getWhoClicked();
    BrowsePage page = browseInventory.get(p);
    if (e.getInventory().equals(mainInventory)) {
      e.setCancelled(true);
      if (e.getClickedInventory() != e.getInventory()) return;
      if (item.getType() == Material.PAPER) updatePortalsMenu(p, 0);
      if (item.getType() == Material.CHEST)
        if (p.hasPermission("dimensions.forceupdatebrowser")) {
          catalog.show(p, e.isShiftClick(), portals -> showBrowsePage(p, 0, portals));
        } else {
          p.sendMessage(
              DimensionsSettings.getPrefix()
                  .append(Component.text("You do not have the ", NamedTextColor.RED))
                  .append(
                      Component.text("dimensions.forceupdatebrowser", NamedTextColor.RED)
                          .decorate(TextDecoration.UNDERLINED))
                  .append(
                      Component.text(" permission to do perform that action", NamedTextColor.RED)));
        }
      ;
    } else if (portalsInventory.containsKey(p)
        && e.getInventory().equals(portalsInventory.get(p))) {
      e.setCancelled(true);
      Inventory current = e.getInventory();
      if (!(current.getHolder() instanceof LocalPage local)) return;
      int slot = e.getRawSlot();
      if (slot < 0 || slot >= current.getSize()) return;
      if (slot >= LocalPage.SIZE) {
        int target = local.target(slot);
        if (target != local.page)
          DimensionsScheduler.runEntityDelayed(
              p,
              Dimensions.getInstance(),
              () -> {
                if (current.equals(p.getOpenInventory().getTopInventory()))
                  updatePortalsMenu(p, target);
              },
              null,
              1);
        return;
      }
      var displayName = item.getItemMeta().displayName();
      if (displayName == null) return;
      String name = PlainTextComponentSerializer.plainText().serialize(displayName);
      if (name.isBlank()) {
        return;
      } else {
        CustomPortal portal = Dimensions.getCustomPortalManager().getCustomPortal(name);
        if (portal != null) {
          p.sendMessage(PortalCommand.describe(portal, null));
        } else {
          p.sendMessage(
              DimensionsSettings.getPrefix()
                  .append(Component.text("There was a problem, please try reloading the plugin.")));
        }
      }
    } else if (page != null && e.getInventory().equals(page.inventory())) {
      e.setCancelled(true);
      if (e.getClickedInventory() != e.getInventory()) return;
      int slot = e.getRawSlot();
      if (slot == 45 || slot == 53) {
        showBrowsePage(p, page.page() + (slot == 45 ? -1 : 1), page.portals());
        return;
      }
      int index = page.page() * 45 + slot;
      if (slot < 0 || slot >= 45 || index >= page.portals().size()) return;
      CachedPortal cached = page.portals().get(index);
      if (e.isShiftClick()) {
        try {
          if (cached.download(p)) {
            p.sendMessage(
                DimensionsSettings.getPrefix()
                    .append(
                        Component.text(
                            "The portal has been succesfully downloaded, please use ",
                            NamedTextColor.GREEN))
                    .append(
                        Component.text("/dim reload", NamedTextColor.GREEN)
                            .decorate(TextDecoration.UNDERLINED))
                    .append(Component.text(" to apply changes.", NamedTextColor.GREEN)));
          }
        } catch (IOException e1) {
          p.sendMessage(
              DimensionsSettings.getPrefix()
                  .append(
                      Component.text(
                          "There was an issue while trying to download the file.",
                          NamedTextColor.RED)));
          e1.printStackTrace();
        }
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

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void onClose(InventoryCloseEvent e) {
    if (e.getInventory().equals(portalsInventory.get(e.getPlayer()))) {
      portalsInventory.remove(e.getPlayer());
    }

    if (e.getInventory().equals(mainInventory)) catalog.cancel(e.getPlayer().getUniqueId());
    BrowsePage page = browseInventory.get(e.getPlayer());
    if (page != null && e.getInventory().equals(page.inventory())) {
      browseInventory.remove(e.getPlayer(), page);
    }
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    Player player = event.getPlayer();
    catalog.forget(player.getUniqueId());
    browseInventory.remove(player);
    portalsInventory.remove(player);
  }
}

final class CachedPortal {

  private String id;
  private String file;
  private String creator;
  private int likes;
  private String block;
  private String yml;

  private CachedPortal(
      String id, String file, String creator, int likes, String block, String yml) {
    this.id = id;
    this.file = file;
    this.creator = creator;
    this.likes = likes;
    this.block = block;
    this.yml = yml;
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
    return new CachedPortal(
        id,
        Objects.requireNonNull((String) map.get("file")),
        Objects.toString(map.get("creator"), "Unknown"),
        map.get("likes") instanceof Number likes ? likes.intValue() : 0,
        Objects.toString(map.get("block"), "STONE"),
        Objects.requireNonNull((String) map.get("yml")));
  }
}
