# Custom Worlds Addon

Create a destination world when Dimensions registers an enabled portal. A portal with `Enable: false` leaves its destination alone, even when a generator is configured. The add-on uses the portal's destination world name. If the world is already loaded, the add-on reuses it and leaves its generator unchanged.

## Configuration

Add this section to the portal configuration.

```yaml
Addon:
  WorldGenerator:
    Name: "VOID"
    Environment: "NORMAL"
    Seed: 12345
    SpawnPlatform: true
```

- `DEFAULT` generates the add-on's terrain, including hills, caves and ores.
- `VOID` leaves new chunks empty and disables structure generation. The world spawn is centered at X 8.5 and Z 8.5, normally at Y 64. In short worlds the generator adjusts the height to leave room for the player.
- `SpawnPlatform` is optional and applies only to `VOID`. Set it to `true` to generate a 3×3 bedrock floor under the world spawn. **The default is false.** An empty world has no floor at spawn. Provide a landing area before sending players there. The pad only generates with a new origin chunk and does not follow individual portal exits.
- `Environment` accepts `NORMAL`, `NETHER` and `THE_END`. It defaults to `NORMAL`.
- Omit `Seed` to let the server choose. Enter a signed 64-bit decimal integer to reproduce a world. A quoted value such as `Seed: '9223372036854775807'` keeps every digit through the editor. Invalid seeds and invalid VOID platform switches stop creation and log a warning.

Use a new destination world name when trying a generator. Changing the settings does not replace existing chunks.
