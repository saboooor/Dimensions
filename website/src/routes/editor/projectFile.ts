import { type EditorState, type History, record, snapshot } from './history';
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
const invalid = 'Choose a valid Dimensions project file (.dimensions.json).';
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
  const file = new File([normalized], portalID + '.dimensions.json', {
    type: 'application/json',
  });
  if (file.size > maxBytes) throw new ProjectFileError(tooLarge);
  return file;
}

function safeSettings(value: unknown, depth = 0): boolean {
  if (depth > 40) return false;
  if (typeof value === 'number') return Number.isFinite(value);
  if (typeof value !== 'object' || value == null) return true;
  return Object.entries(value).every(
    ([key, child]) =>
      !key
        .split('.')
        .some((part) =>
          ['__proto__', 'prototype', 'constructor'].includes(part)
        ) && safeSettings(child, depth + 1)
  );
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

function normalize(value: unknown, message: string) {
  const project = safeSettings(value) ? validateProject(value) : null;
  if (
    !project?.portalID ||
    !validPortalName(project.portalID) ||
    !project.particleLayers ||
    !project.particleFreq
  )
    throw new ProjectFileError(message);
  const seen = new Set<string>();
  const particleLayers = project.particleLayers.map((layer, index) => {
    if (
      Object.hasOwn(Object.prototype, layer.shape.type) ||
      Object.keys(layer.shape.params).some((key) =>
        Object.hasOwn(Object.prototype, key)
      )
    )
      throw new ProjectFileError(message);
    let id = layer.id || 'layer-' + index;
    while (seen.has(id)) id += '-' + index;
    seen.add(id);
    return { ...layer, id };
  });
  return {
    portalID: project.portalID,
    data: project.data,
    addons: project.addons,
    particleLayers,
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
  const { particleLayers, particleFreq, ...base } = decode(await file.text());
  if (before !== snapshot(store))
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
