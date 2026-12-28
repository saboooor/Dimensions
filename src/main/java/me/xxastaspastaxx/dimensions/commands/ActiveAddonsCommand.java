package me.xxastaspastaxx.dimensions.commands;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import me.xxastaspastaxx.dimensions.Dimensions;
import me.xxastaspastaxx.dimensions.addons.DimensionsAddon;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

/** Read-only diagnostics for console and in-game administrators. */
final class ActiveAddonsCommand extends DimensionsCommand {
  ActiveAddonsCommand() {
    super("addons", "[filter] [page]", new String[0], "List active add-ons", "", true);
  }

  private record Entry(String name, String version, String priority, String description) {
    Entry(DimensionsAddon addon) {
      this(
          Objects.toString(addon.getName(), addon.getClass().getSimpleName()),
          Objects.toString(addon.getVersion(), "unknown"),
          Objects.toString(addon.getAddonPriority(), ""),
          Objects.toString(addon.getDescription(), ""));
    }

    boolean matches(String filter) {
      return filter.isEmpty()
          || name.toLowerCase(Locale.ROOT).contains(filter)
          || version.toLowerCase(Locale.ROOT).contains(filter)
          || priority.toLowerCase(Locale.ROOT).contains(filter)
          || description.toLowerCase(Locale.ROOT).contains(filter);
    }

    Component row() {
      var result =
          Component.text(name, NamedTextColor.GREEN)
              .append(
                  Component.text(
                      " · Dimensions " + version + " · " + priority, NamedTextColor.GRAY));
      return description.isBlank()
          ? result
          : result.append(Component.text(" — " + description, NamedTextColor.WHITE));
    }
  }

  private List<Entry> entries(String filter) {
    var manager = Dimensions.getAddonManager();
    if (manager == null) return List.of();
    return manager.getActiveAddons().stream()
        .map(Entry::new)
        .filter(entry -> entry.matches(filter))
        .sorted(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER))
        .toList();
  }

  @Override
  public void execute(CommandSender sender, String[] args) {
    var query = CommandListing.parse(args);
    var found = entries(query.filter());
    CommandListing.sendPage(
        sender,
        found,
        query.page(),
        "Active add-ons (" + found.size() + ")",
        query.filter().isEmpty() ? "No add-ons are active." : "No matching active add-ons.",
        Entry::row);
  }

  @Override
  public List<String> onTabComplete(CommandSender sender, String[] args) {
    if (args.length < 2) return List.of();
    int last = args.length - 1;
    String prefix = args[last].toLowerCase(Locale.ROOT);
    var found = entries(CommandListing.filterText(args, last));
    var options = new ArrayList<String>();
    if (last == 1)
      for (Entry entry : found)
        if (entry.name().toLowerCase(Locale.ROOT).startsWith(prefix)) options.add(entry.name());
    return CommandListing.addPages(options, prefix, found.size());
  }
}
