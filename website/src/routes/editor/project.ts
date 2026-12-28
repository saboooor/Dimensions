import type { LayerData } from './lib/types';
import type { PortalProject } from './projectSchema';

export function validPortalName(name: string) {
  return (
    /^[\p{L}\p{N}_.-]+$/u.test(name) &&
    name !== '.' &&
    name !== '..' &&
    new TextEncoder().encode(name).length <= 251
  );
}

export function initialDesign(project: PortalProject | null, name: string) {
  const data = project?.data;
  return {
    portalID: name || project?.portalID || 'testPortal',
    portalEnabled: data?.Enable ?? true,
    frameBlock: data?.['Portal.Frame.Material'] ?? 'OBSIDIAN',
    portalBlock: data?.['Portal.InsideMaterial'] ?? 'NETHER_PORTAL',
    lighterBlock: data?.['Portal.LighterMaterial'] ?? 'FLINT_AND_STEEL',
    width: data?.['Portal.MinimumWidth'] ?? 4,
    height: data?.['Portal.MinimumHeight'] ?? 5,
    targetWorld: data?.['World.Name'] ?? 'world_nether',
    teleportDelay: data?.['Options.TeleportDelay'] ?? 4,
    enableParticles: data?.['Options.EnableParticles'] ?? true,
    exitPortalEnable: data?.['Options.ExitPortal.Enable'] ?? true,
  };
}

export type EditorDesign = ReturnType<typeof initialDesign> & {
  // Preserve advanced settings from an opened file independently of the server's save token.
  fileBase?: string | null;
  addons: { name: string; enabled: boolean }[];
  particleLayers: LayerData[];
  particleFreq: number;
};

function material(value: string, previous: unknown, fallback: string) {
  // Preserve existing spelling and case-sensitive namespaced IDs on a round trip.
  if (!value) return fallback;
  return value === previous || value.includes(':')
    ? value
    : value.toUpperCase();
}

export function buildProject(
  store: EditorDesign,
  loaded: PortalProject | null
) {
  const original = store.fileBase
    ? (JSON.parse(store.fileBase) as PortalProject)
    : loaded;
  const id = store.portalID || 'testPortal';
  const previous = original?.data;
  const addons = store.addons
    .filter((addon) => addon.enabled)
    .map((addon) => addon.name);
  for (const name of original?.addons ?? []) {
    if (!store.addons.some((addon) => addon.name === name)) addons.push(name);
  }

  return {
    ...original,
    portalID: id,
    data: {
      configVersion: '4.0.0',
      'Portal.Frame.Face': 'all',
      'Portal.ParticlesColor': '255;255;255',
      'Options.AllowedWorlds': [],
      'Options.ExitPortal.FixedWidth': -1,
      'Options.ExitPortal.FixedHeight': -1,
      'Entities.Transformation': [],
      'Entities.Spawning.Delay': 0,
      'Entities.Spawning.List': [],
      ...previous,
      Enable: store.portalEnabled,
      DisplayName:
        previous?.DisplayName && previous.DisplayName !== original?.portalID
          ? previous.DisplayName
          : id,
      'Portal.Frame.Material': material(
        store.frameBlock,
        previous?.['Portal.Frame.Material'],
        'OBSIDIAN'
      ),
      'Portal.InsideMaterial': material(
        store.portalBlock,
        previous?.['Portal.InsideMaterial'],
        'NETHER_PORTAL'
      ),
      'Portal.LighterMaterial': material(
        store.lighterBlock,
        previous?.['Portal.LighterMaterial'],
        'FLINT_AND_STEEL'
      ),
      'Portal.MinimumWidth': store.width,
      'Portal.MinimumHeight': store.height,
      'Portal.MaximumWidth': Math.max(
        store.width,
        Number(previous?.['Portal.MaximumWidth']) ||
          Math.max(store.width + 10, 14)
      ),
      'Portal.MaximumHeight': Math.max(
        store.height,
        Number(previous?.['Portal.MaximumHeight']) ||
          Math.max(store.height + 10, 15)
      ),
      'World.Name': store.targetWorld || 'world_nether',
      'Options.TeleportDelay': store.teleportDelay,
      'Options.EnableParticles': store.enableParticles,
      'Options.ExitPortal.Enable': store.exitPortalEnable,
    },
    addons,
    particleLayers: store.particleLayers,
    particleFreq: store.particleFreq,
  };
}

export function portalPreview(canvas?: HTMLCanvasElement) {
  if (!canvas?.width || !canvas.height) return;
  try {
    const thumbnail = document.createElement('canvas');
    thumbnail.width = 256;
    thumbnail.height = 256;
    const ctx = thumbnail.getContext('2d');
    if (!ctx) return;
    const scale = Math.min(256 / canvas.width, 256 / canvas.height);
    const width = canvas.width * scale;
    const height = canvas.height * scale;
    ctx.drawImage(canvas, (256 - width) / 2, (256 - height) / 2, width, height);
    return thumbnail.toDataURL('image/png');
  } catch {
    // A missing canvas preview should not prevent saving the configuration.
    return;
  }
}
