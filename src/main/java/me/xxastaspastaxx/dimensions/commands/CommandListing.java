package me.xxastaspastaxx.dimensions.commands;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

/** Help, permission and add-on lists share the same filter and page boundaries. */
final class CommandListing {
  private static final int PAGE_SIZE = 5;

  private CommandListing() {}

  private static List<DimensionsCommand> filter(
      List<DimensionsCommand> commands, String query, boolean permissions) {
    if (query.isEmpty()) return commands;
    return commands.stream()
        .filter(
            command ->
                command.getCommand().toLowerCase(Locale.ROOT).contains(query)
                    || Arrays.stream(command.getAliases())
                        .anyMatch(alias -> alias.toLowerCase(Locale.ROOT).contains(query))
                    || command.getDescription().toLowerCase(Locale.ROOT).contains(query)
                    || (permissions
                        && command.getPermission().toLowerCase(Locale.ROOT).contains(query)))
        .toList();
  }

  record Query(String filter, int page) {}

  static String filterText(String[] args, int end) {
    return end <= 1
        ? ""
        : String.join(" ", Arrays.copyOfRange(args, 1, end)).trim().toLowerCase(Locale.ROOT);
  }

  static Query parse(String[] args) {
    int end = args.length;
    int page = 1;
    // A trailing number is always the page, including the original /dim help 2 form.
    if (end > 1 && args[end - 1].matches("[+-]?[0-9]+")) {
      String last = args[--end];
      try {
        page = Integer.parseInt(last);
      } catch (NumberFormatException ignored) {
        page = last.startsWith("-") ? 1 : Integer.MAX_VALUE;
      }
    }
    return new Query(filterText(args, end), page);
  }

  public static void send(
      CommandSender sender, String[] args, List<DimensionsCommand> commands, boolean permissions) {
    var query = parse(args);
    var matches = filter(commands, query.filter(), permissions);
    sendPage(
        sender,
        matches,
        query.page(),
        permissions ? "Command permissions:" : "Commands list:",
        "No matching commands.",
        cmd -> {
          String usage = ("/dim " + cmd.getCommand() + " " + cmd.getArgs()).stripTrailing();
          return Component.text(usage + " ")
              .append(Component.text("-", NamedTextColor.RED))
              .append(
                  Component.text(
                      " " + (permissions ? cmd.getPermission() : cmd.getDescription()),
                      NamedTextColor.GRAY));
        });
  }

  static <T> void sendPage(
      CommandSender sender,
      List<T> matches,
      int page,
      String title,
      String empty,
      Function<T, Component> row) {
    var message = Component.text().append(DimensionsSettings.getPrefix());
    if (matches.isEmpty()) {
      sender.sendMessage(message.append(Component.text(empty, NamedTextColor.GRAY)).build());
      return;
    }
    int pages = Math.ceilDiv(matches.size(), PAGE_SIZE);
    page = Math.clamp(page, 1, pages);
    int from = (page - 1) * PAGE_SIZE;
    message.append(Component.text(title));
    for (T entry : matches.subList(from, Math.min(from + PAGE_SIZE, matches.size())))
      message.append(Component.newline()).append(row.apply(entry));
    if (pages > 1) message.append(Component.text("\n\n**Page " + page + "/" + pages + "**"));
    sender.sendMessage(message.build());
  }

  public static List<String> complete(
      String[] args, List<DimensionsCommand> commands, boolean permissions) {
    if (args.length < 2) return List.of();
    int last = args.length - 1;
    List<DimensionsCommand> matches = filter(commands, filterText(args, last), permissions);
    String prefix = args[last].toLowerCase(Locale.ROOT);
    List<String> options = new ArrayList<>();
    if (last == 1 && !prefix.isEmpty()) {
      for (DimensionsCommand cmd : matches) {
        if (cmd.getCommand().toLowerCase(Locale.ROOT).startsWith(prefix))
          options.add(cmd.getCommand());
      }
    }
    return addPages(options, prefix, matches.size());
  }

  static List<String> addPages(List<String> options, String prefix, int count) {
    int pages = Math.ceilDiv(count, PAGE_SIZE);
    for (int i = 1; i <= pages; i++) {
      String page = Integer.toString(i);
      if (page.startsWith(prefix)) options.add(page);
    }
    return options;
  }
}
