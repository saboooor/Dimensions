package me.xxastaspastaxx.dimensions.commands;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import me.xxastaspastaxx.dimensions.settings.DimensionsSettings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

/** The regular and admin help and permission lists share the same filter and page boundaries. */
final class CommandListing {
  private static final int PAGE_SIZE = 5;

  private CommandListing() {}

  private static List<DimensionsCommand> filter(
      List<DimensionsCommand> commands, String[] args, int end, boolean permissions) {
    if (end <= 1) return commands;
    String query =
        String.join(" ", Arrays.copyOfRange(args, 1, end)).trim().toLowerCase(Locale.ROOT);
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

  public static void send(
      CommandSender sender, String[] args, List<DimensionsCommand> commands, boolean permissions) {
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
    List<DimensionsCommand> matches = filter(commands, args, end, permissions);
    var message = Component.text().append(DimensionsSettings.getPrefix());
    if (matches.isEmpty()) {
      sender.sendMessage(
          message.append(Component.text("No matching commands.", NamedTextColor.GRAY)).build());
      return;
    }
    int pages = Math.ceilDiv(matches.size(), PAGE_SIZE);
    page = Math.clamp(page, 1, pages);
    int from = (page - 1) * PAGE_SIZE;
    message.append(Component.text(permissions ? "Command permissions:" : "Commands list:"));
    for (var cmd : matches.subList(from, Math.min(from + PAGE_SIZE, matches.size()))) {
      String usage = ("/dim " + cmd.getCommand() + " " + cmd.getArgs()).stripTrailing();
      message
          .append(Component.newline())
          .append(Component.text(usage + " "))
          .append(Component.text("-", NamedTextColor.RED))
          .append(
              Component.text(
                  " " + (permissions ? cmd.getPermission() : cmd.getDescription()),
                  NamedTextColor.GRAY));
    }
    if (pages > 1) message.append(Component.text("\n\n**Page " + page + "/" + pages + "**"));
    sender.sendMessage(message.build());
  }

  public static List<String> complete(
      String[] args, List<DimensionsCommand> commands, boolean permissions) {
    if (args.length < 2) return List.of();
    int last = args.length - 1;
    List<DimensionsCommand> matches = filter(commands, args, last, permissions);
    String prefix = args[last].toLowerCase(Locale.ROOT);
    List<String> options = new ArrayList<>();
    if (last == 1 && !prefix.isEmpty()) {
      for (DimensionsCommand cmd : matches) {
        if (cmd.getCommand().toLowerCase(Locale.ROOT).startsWith(prefix))
          options.add(cmd.getCommand());
      }
    }
    int pages = Math.ceilDiv(matches.size(), PAGE_SIZE);
    for (int i = 1; i <= pages; i++) {
      String page = Integer.toString(i);
      if (page.startsWith(prefix)) options.add(page);
    }
    return options;
  }
}
