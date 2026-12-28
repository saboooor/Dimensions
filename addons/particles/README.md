# Particles Addon

Use particle packs to play effects while a portal is lit. Each pack can draw at the portal center, on every tile, or both. The Timed Portals add-on can also play a pack as a countdown effect.

## Configuration

Copy the example packs from [the bundle](../../bundle/addons/Particles) into `plugins/Dimensions/ParticlePacks/`. Use their filenames without the `.yml` extension in your portal configuration.

```yaml
Addon:
  Particles:
    - "spiral"
    - "default"
```

To create your own pack, save the following as `plugins/Dimensions/ParticlePacks/sparks.yml` and add `"sparks"` to that list.

```yaml
start:
  - "frequency = 10"
portal:
  play:
    - "play FLAME locX locY locZ 5 0.25 0.5 0.25"
tile:
  play:
    - "play DUST locX locY locZ 1 0 0 0 DustOptions(Color(120,60,255),1.5)"
```

Frequency is measured in server ticks and defaults to 20. Dust accepts RGB channels from 0 to 255 and a positive size. With no options, dust defaults to red at size 1. Older packs can still use `REDSTONE` for `DUST` and `SMOKE_LARGE` for `LARGE_SMOKE`. Particle types that require other data such as a block or item are unsupported. Invalid commands are skipped and the first one in each pack is logged.

See the [particle pack guide](https://dimensions.luminescent.dev/docs/addons/premium-addons/particles-addon/) for variables and loop examples.
