import { addonFields, editAddons } from './addonSettings';
import { entityTravel, editEntityTravel } from './entityTravel';
import { exitSide, frameMaximum } from './frameSize';
import { sourceWorlds, sourceWorldsText } from './sourceWorlds';
import { isSection } from '../../util/portalSettings';
import type { LayerData } from './lib/types';
import type { PortalProject } from './projectSchema';

export function validPortalName(name: string) {
  return (
    /^[\p{L}\p{N}_.-]+$/u.test(name) &&
    !name.startsWith('.') &&
    new TextEncoder().encode(name).length <= 251
  );
}

// The plugin measures the distance between corner blocks. Show the full
// block count to match the dimensions on the Design tab.
function exitLength(offset: unknown) {
  return typeof offset === 'number' && offset !== -1 ? offset + 1 : null;
}

function exitOffset(blocks: number | null, previous: unknown) {
  if (blocks !== null) return blocks - 1;
  return previous === 'skip' ? 'skip' : -1;
}

export type PortalOrientation = 'vertical' | 'horizontal' | 'both';

function orientationOf(data?: PortalProject['data']): PortalOrientation {
  const flag =
    data?.['Addon.HorizontalPortal'] ??
    (isSection(data?.Addon) ? data.Addon.HorizontalPortal : undefined);
  if (flag === 'both') return 'both';
  return flag === true || flag === 'true' ? 'horizontal' : 'vertical';
}

function orientationEdit(
  orientation: PortalOrientation,
  data?: PortalProject['data']
) {
  // Leave unedited YAML alone, including booleans and absence of the add-on.
  if (orientationOf(data) === orientation) return {};
  const value =
    orientation === 'both' ? 'both' : String(orientation === 'horizontal');
  if (isSection(data?.Addon) && !Object.hasOwn(data, 'Addon.HorizontalPortal'))
    return { Addon: { ...data.Addon, HorizontalPortal: value } };
  return { 'Addon.HorizontalPortal': value };
}

// Older files used Addon.LightAPI.Level. As on the server, an explicit
// Options.LightLevel (including zero) takes precedence over that setting.
function portalLight(data?: PortalProject['data']) {
  const addon = isSection(data?.Addon) ? data.Addon : undefined;
  const api = data?.['Addon.LightAPI'] ?? addon?.LightAPI;
  const level =
    data?.['Options.LightLevel'] ??
    data?.['Addon.LightAPI.Level'] ??
    (isSection(api) ? api.Level : undefined);
  return typeof level === 'number'
    ? Math.max(0, Math.min(15, Math.trunc(level)))
    : 0;
}

export function initialDesign(project: PortalProject | null, name: string) {
  const data = project?.data;
  return {
    portalID: name || project?.portalID || 'testPortal',
    portalEnabled: data?.Enable ?? true,
    orientation: orientationOf(data),
    ...addonFields(data),
    lightLevel: portalLight(data),
    frameBlock: data?.['Portal.Frame.Material'] ?? 'OBSIDIAN',
    portalBlock: data?.['Portal.InsideMaterial'] ?? 'NETHER_PORTAL',
    lighterBlock: data?.['Portal.LighterMaterial'] ?? 'FLINT_AND_STEEL',
    width: data?.['Portal.MinimumWidth'] ?? 4,
    height: data?.['Portal.MinimumHeight'] ?? 5,
    // Null keeps the imported limit, or the automatic limit for a new design.
    maxWidth: null as number | null,
    maxHeight: null as number | null,
    targetWorld: data?.['World.Name'] ?? 'world_nether',
    allowedWorlds: sourceWorldsText(data?.['Options.AllowedWorlds']),
    entityTravel: entityTravel(data),
    teleportDelay: data?.['Options.TeleportDelay'] ?? 4,
    enableParticles: data?.['Options.EnableParticles'] ?? true,
    exitPortalEnable: data?.['Options.ExitPortal.Enable'] ?? true,
    exitWidth: exitLength(data?.['Options.ExitPortal.FixedWidth']),
    exitHeight: exitLength(data?.['Options.ExitPortal.FixedHeight']),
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

function baseProject(store: EditorDesign, loaded: PortalProject | null) {
  return store.fileBase
    ? (JSON.parse(store.fileBase) as PortalProject)
    : loaded;
}

export function exitSettings(
  store: EditorDesign,
  loaded: PortalProject | null
) {
  const data = baseProject(store, loaded)?.data;
  const flat = store.orientation === 'horizontal';
  const width = exitSide(
    store.exitWidth,
    store.width,
    frameMaximum(
      store.width,
      store.maxWidth ?? data?.['Portal.MaximumWidth'],
      14
    )
  );
  const height = exitSide(
    store.exitHeight,
    store.height,
    frameMaximum(
      store.height,
      store.maxHeight ?? data?.['Portal.MaximumHeight'],
      15
    )
  );
  return {
    width,
    height,
    flat,
    mixed: store.orientation === 'both',
    canEditOrientation: data?.Addon === undefined || isSection(data.Addon),
    invalid:
      store.exitPortalEnable && (width.invalid || (!flat && height.invalid)),
  };
}

export function buildProject(
  store: EditorDesign,
  loaded: PortalProject | null
) {
  const original = baseProject(store, loaded);
  const id = store.portalID || 'testPortal';
  const previous = original?.data;
  const settings = editAddons(
    { ...previous, ...orientationEdit(store.orientation, previous) },
    store
  );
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
      'Entities.Transformation': [],
      'Entities.Spawning.Delay': 0,
      'Entities.Spawning.List': [],
      ...editEntityTravel(settings, store.entityTravel),
      ...(store.lightLevel === portalLight(previous)
        ? {}
        : { 'Options.LightLevel': store.lightLevel }),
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
      'Portal.MaximumWidth': frameMaximum(
        store.width,
        store.maxWidth ?? previous?.['Portal.MaximumWidth'],
        14
      ),
      'Portal.MaximumHeight': frameMaximum(
        store.height,
        store.maxHeight ?? previous?.['Portal.MaximumHeight'],
        15
      ),
      'World.Name': store.targetWorld || 'world_nether',
      'Options.AllowedWorlds':
        store.allowedWorlds === null
          ? previous?.['Options.AllowedWorlds']
          : sourceWorlds(store.allowedWorlds),
      'Options.TeleportDelay': store.teleportDelay,
      'Options.EnableParticles': store.enableParticles,
      'Options.ExitPortal.Enable': store.exitPortalEnable,
      'Options.ExitPortal.FixedWidth': exitOffset(
        store.exitWidth,
        previous?.['Options.ExitPortal.FixedWidth']
      ),
      'Options.ExitPortal.FixedHeight': exitOffset(
        store.exitHeight,
        previous?.['Options.ExitPortal.FixedHeight']
      ),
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
