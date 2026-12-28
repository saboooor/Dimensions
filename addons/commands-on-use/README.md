# Commands On Use Addon

Run console or player commands when an entity uses a portal. Add the following
to the portal YAML file.

```yaml
Addon:
  DisableTeleport: false
  Commands:
    - "console;true;say %entity% used %portal%!"
    - "player;%originalWorld%==lobby && %zAxis%;warp spawn"
    - "console;%entity%==Steve;tell Steve Your UUID is %entityID%"
```

Each entry has three fields separated by semicolons. Choose `console` or
`player`, enter a condition or `true`, then write the command without its leading
slash. The command itself may contain semicolons. Mobs only run console entries.
A malformed entry is skipped so later commands can still run.

Use `==` and `!=` for names or numbers. The operators `<`, `<=`, `>` and `>=`
compare numbers. Combine conditions with `&&`, `||` and parentheses.
[PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) is
optional and expands player placeholders in both conditions and commands.

Set `Addon.DisableTeleport` to `true` to use the portal as a command trigger
without the usual Dimensions teleport.
