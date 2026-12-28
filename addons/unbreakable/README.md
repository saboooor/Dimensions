# Unbreakable Addon

Protect a portal against selected causes of damage. Add the rules to that portal’s YAML file.

```yaml
Addon:
  Unbreakable:
    - PLAYER
    - PLAYER_INSIDE
    - EXPLOSION
```

`PLAYER` covers breaking frame blocks. `PLAYER_INSIDE` covers hitting the inside of a portal. `EXPLOSION` is shorthand for `ENTITY` and `BLOCK_PHYSICS`. The second rule also protects against other environmental changes such as burning and decay. Nearby terrain can still take damage.

Use a single name or a list. Names are case-insensitive. Omit the key or use `[]` to remove protection. An unknown cause prevents that portal definition from loading. See the [cause reference](https://dimensions.luminescent.dev/docs/addons/premium-addons/unbreakable-addon/).
