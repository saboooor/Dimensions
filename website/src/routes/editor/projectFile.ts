import { isSection } from '../../util/portalSettings';
import { maxFrameSize } from './frameSize';
import { intYaml11Tag, load, YAML11_SCHEMA } from 'js-yaml';
import {
  type EditorState,
  type History,
  record,
  sameSnapshot,
  snapshot,
} from './history';
import {
  buildProject,
  initialDesign,
  validPortalName,
  type EditorDesign,
} from './project';
import { validateProject, type PortalProject } from './projectSchema';

const maxBytes = 1024 * 1024;
const format = 'dimensions-project';
const tooLarge = 'Choose a project file of 1 MiB or less.';
const invalid =
  'Choose a Dimensions project (.dimensions.json) or a portal (.yml or .yaml).';
export class ProjectFileError extends Error {}

// Backups contain only the design. Never import a database ID, save token or access settings.
export function projectFile(store: EditorDesign, source: PortalProject | null) {
  if (!validPortalName(store.portalID))
    throw new ProjectFileError(
      'Enter a valid portal ID before saving a project file.'
    );
  const { portalID, data, addons, particleLayers, particleFreq } = buildProject(
    store,
    source
  );
  // Normalize layer IDs and key order before writing so a round trip is stable.
  const project = normalize(
    { portalID, data, addons, particleLayers, particleFreq },
    'Check the design settings and particle layers before saving a project file.'
  );
  const normalized =
    JSON.stringify({ format, version: 1, project }, null, 2) + '\n';
  // A valid server ID plus the longer project extension can exceed a file system's limit.
  const filename = portalID + '.dimensions.json';
  const file = new File(
    [normalized],
    new TextEncoder().encode(filename).length <= 255
      ? filename
      : 'portal.dimensions.json',
    {
      type: 'application/json',
    }
  );
  if (file.size > maxBytes) throw new ProjectFileError(tooLarge);
  return file;
}

function decode(raw: string) {
  let content: {
    format?: unknown;
    version?: unknown;
    project?: unknown;
  } | null;
  try {
    content = JSON.parse(raw) as typeof content;
  } catch {
    throw new ProjectFileError(invalid);
  }
  if (content?.format !== format || content.version !== 1)
    throw new ProjectFileError(invalid);
  return normalize(content.project, invalid);
}

const portalFlags = new Set([
  'Enable',
  'Options.EnableParticles',
  'Options.EnableEntitiesTeleport',
  'Options.EnableMobsTeleport',
  'Options.BuildExitPortal',
  'Options.ExitPortal.Enable',
]);

const portalIntegers = new Set([
  'Portal.MinimumWidth',
  'Portal.MaximumWidth',
  'Portal.MinimumHeight',
  'Portal.MaximumHeight',
  'Options.ExitPortal.FixedWidth',
  'Options.ExitPortal.FixedHeight',
  'Options.TeleportDelay',
  'Options.LightLevel',
  'Addon.LightAPI.Level',
]);
const portalSections = new Set([
  'Portal',
  'Options',
  'Options.ExitPortal',
  'Addon',
  'Addon.LightAPI',
  'Addon.WorldGenerator',
]);

// Retain the source digits before the YAML loader rounds an integer to a JS
// number. Only a known 64-bit field may turn this marker into project data.
class LargeInteger {
  constructor(readonly source: string) {}
}
const portalYaml = YAML11_SCHEMA.withTags({
  ...intYaml11Tag,
  resolve(source, explicit, tag) {
    const value = intYaml11Tag.resolve(source, explicit, tag);
    return typeof value === 'number' && !Number.isSafeInteger(value)
      ? new LargeInteger(source)
      : value;
  },
});

function worldSeed(raw: unknown) {
  if (typeof raw === 'number' && Number.isSafeInteger(raw)) return raw;
  const text =
    raw instanceof LargeInteger ? raw.source.replaceAll('_', '') : raw;
  if (
    typeof text === 'string' &&
    /^[+-]?\d{1,19}$/.test(text.trim()) &&
    (!(raw instanceof LargeInteger) || !/^[+-]?0/.test(text))
  ) {
    const seed = BigInt(text);
    if (BigInt.asIntN(64, seed) === seed) return text;
  }
  throw new ProjectFileError(
    'Use a signed 64-bit decimal integer for Addon.WorldGenerator.Seed.'
  );
}

// Normalize the freshly decoded YAML only. Backups keep strict types and add-on
// messages can literally say "false". Both nested and dotted paths are valid.
function normalizeServerSettings(data: unknown, prefix = '') {
  if (!isSection(data)) return;
  for (const [key, raw] of Object.entries(data)) {
    const path = prefix + key;
    if (portalSections.has(path)) {
      normalizeServerSettings(raw, path + '.');
    } else if (path === 'Addon.WorldGenerator.Seed') {
      data[key] = worldSeed(raw);
    } else if (portalIntegers.has(path)) {
      const value =
        typeof raw === 'string' && /^[+-]?\d+$/.test(raw.trim())
          ? Number(raw)
          : raw;
      if (
        typeof value !== 'number' ||
        !Number.isInteger(value) ||
        value < -2147483648 ||
        value > 2147483647
      )
        throw new ProjectFileError(
          `Check ${path}. Use a whole number in the 32-bit integer range.`
        );
      data[key] = value;
    } else if (path === 'Options.AllowedWorlds' && typeof raw === 'string') {
      data[key] = [raw];
    } else if (portalFlags.has(path) && typeof raw === 'string') {
      const value = raw.trim().toLowerCase();
      if (value === 'true' || value === 'false') data[key] = value === 'true';
    }
  }
}

function decodePortal(raw: string, name: string) {
  let data: unknown;
  try {
    data = load(raw, {
      schema: portalYaml,
      maxAliases: 0,
      maxTotalMergeKeys: 0,
      maxDepth: 40,
    });
  } catch {
    throw new ProjectFileError(
      'Choose one valid portal YAML document without aliases or merged keys.'
    );
  }
  normalizeServerSettings(data);
  // CustomPortalLoader strips only .yml. A legacy .yaml suffix is part of the ID.
  const portalID = name.replace(/\.yml$/i, '');
  if (!validPortalName(portalID))
    throw new ProjectFileError('Rename the file using a valid portal ID.');
  const project = normalize(
    { portalID, data, addons: [], particleLayers: [], particleFreq: 20 },
    `Check the portal settings. Use whole frame dimensions from 3 to ${maxFrameSize} blocks.`
  );
  if (!project.data['Portal.Frame.Material'])
    throw new ProjectFileError(
      'Choose a Dimensions portal YAML file with Portal.Frame.Material.'
    );

  // Match the server when optional settings are missing from a hand-written file.
  project.data = {
    DisplayName: 'Unnamed',
    'Portal.ParticlesColor': '0;0;0',
    'Portal.MinimumWidth': 3,
    'Portal.MinimumHeight': 4,
    'Portal.MaximumWidth': 14,
    'Portal.MaximumHeight': 15,
    'World.Name': 'world',
    'Entities.Spawning.Delay': '5000-10000',
    ...project.data,
  };
  return project;
}

function normalize(value: unknown, message: string) {
  const project = validateProject(value);
  if (
    !project?.portalID ||
    !validPortalName(project.portalID) ||
    !project.particleLayers ||
    !project.particleFreq
  )
    throw new ProjectFileError(message);
  return {
    portalID: project.portalID,
    data: project.data,
    addons: project.addons,
    particleLayers: project.particleLayers,
    particleFreq: project.particleFreq,
  };
}

export async function openProjectFile(
  file: File,
  store: EditorState,
  history: History
) {
  if (file.size > maxBytes) throw new ProjectFileError(tooLarge);
  const before = snapshot(store);
  const raw = await file.text();
  const { particleLayers, particleFreq, ...base } = /\.ya?ml$/i.test(file.name)
    ? decodePortal(raw, file.name)
    : decode(raw);
  if (!sameSnapshot(before, snapshot(store)))
    throw new ProjectFileError(
      'The design changed while opening the file. Open it again to replace the draft.'
    );

  record(history, before);
  Object.assign(store, initialDesign(base, base.portalID), {
    fileBase: JSON.stringify(base),
    particleLayers,
    particleFreq,
    selectedParticleLayerId: particleLayers[0]?.id ?? null,
  });
  for (const addon of store.addons)
    addon.enabled = base.addons.includes(addon.name);
  record(history, snapshot(store));
}
