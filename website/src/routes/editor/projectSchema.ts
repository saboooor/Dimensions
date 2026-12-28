import { z } from '@qwik.dev/router';
import { maxFrameSize } from './frameSize';
import { isSection } from '../../util/portalSettings';

const number = z.number().finite();
const color = number.min(0).max(255);
const material = z.string().regex(/^(minecraft:)?[a-z0-9_.-]+$/i);
const layer = z.object({
  id: z.string().optional(),
  name: z.string(),
  enabled: z.boolean(),
  section: z.string(),
  particle: z.object({
    type: z.string(),
    color: z.object({ r: color, g: color, b: color }),
    size: number.positive(),
  }),
  shape: z.object({
    type: z.string(),
    params: z
      .object({
        density: number.min(0).max(100).optional(),
        count: number.min(0).max(100).optional(),
      })
      .catchall(z.union([number, z.string()])),
  }),
  position: z.object({ x: number, y: number, z: number }),
  animation: z.object({
    rotate: z.boolean(),
    rotateSpeed: number,
    float: z.boolean(),
  }),
});

function safeSettings(value: unknown, depth = 0): boolean {
  if (depth > 40) return false;
  if (typeof value === 'number') return Number.isFinite(value);
  if (typeof value !== 'object' || value == null) return true;
  if (
    !Array.isArray(value) &&
    Object.getPrototypeOf(value) !== Object.prototype &&
    Object.getPrototypeOf(value) !== null
  )
    return false;
  return Object.entries(value).every(
    ([key, child]) =>
      !key
        .split('.')
        .some((part) =>
          ['__proto__', 'prototype', 'constructor'].includes(part)
        ) && safeSettings(child, depth + 1)
  );
}

// The server nests these sections. Pull them into the editor's dotted fields
// before validation, leaving add-on names and their arbitrary inner keys alone.
function editorData(value: unknown) {
  if (!isSection(value)) return value;
  const data = { ...value };
  for (const path of [
    'Portal',
    'Portal.Frame',
    'Options',
    'Options.ExitPortal',
    'World',
    'Entities',
    'Entities.Spawning',
  ]) {
    if (!Object.hasOwn(data, path)) continue;
    const section = data[path];
    if (!isSection(section)) return null;
    delete data[path];
    for (const [name, setting] of Object.entries(section)) {
      const key = path + '.' + name;
      if (!Object.hasOwn(data, key)) data[key] = setting;
    }
  }
  if (typeof data['Options.BuildExitPortal'] === 'boolean')
    data['Options.ExitPortal.Enable'] ??= data['Options.BuildExitPortal'];
  return data;
}

// Validate the fields used to create geometry and form controls. Keep additional
// plugin settings that this editor version does not expose.
const projectSchema = z
  .object({
    portalID: z.string().optional(),
    data: z.preprocess(
      editorData,
      z
        .object({
          Enable: z.boolean().optional(),
          'Portal.Frame.Material': material.optional(),
          'Portal.InsideMaterial': material.optional(),
          'Portal.LighterMaterial': z.string().optional(),
          // Preserve older drafts whose minimum width was two blocks.
          'Portal.MinimumWidth': number
            .int()
            .min(2)
            .max(maxFrameSize)
            .optional(),
          'Portal.MinimumHeight': number
            .int()
            .min(3)
            .max(maxFrameSize)
            .optional(),
          'Options.TeleportDelay': number.nonnegative().optional(),
          'Options.EnableParticles': z.boolean().optional(),
          'Options.ExitPortal.Enable': z.boolean().optional(),
          'World.Name': z.string().optional(),
        })
        .passthrough()
    ),
    addons: z.array(z.string()).default([]),
    particleLayers: z.array(layer).optional(),
    particleFreq: number.positive().optional(),
  })
  .passthrough();

export type PortalProject = z.infer<typeof projectSchema>;

// Selection, duplication and deletion use the ID. Reserve original names first
// so filling in a missing ID cannot take one from a later layer.
function normalizeLayerIds(layers: z.infer<typeof layer>[]) {
  const reserved = new Set(layers.map((item) => item.id));
  const seen = new Set<string>();
  let next = 0;
  return layers.map(({ id, ...settings }) => {
    if (!id?.trim() || seen.has(id)) {
      do id = 'layer-' + next++;
      while (reserved.has(id));
    }
    seen.add(id);
    // Keep the key order stable when a repaired draft is saved a second time.
    return { id, ...settings };
  });
}

export function validateProject(value: unknown) {
  try {
    if (!safeSettings(value)) return null;
    const project = projectSchema.parse(value);
    // Shape and parameter names are used as keys in the UI's lookup tables.
    for (const { shape } of project.particleLayers ?? []) {
      if (
        Object.hasOwn(Object.prototype, shape.type) ||
        Object.keys(shape.params).some((key) =>
          Object.hasOwn(Object.prototype, key)
        )
      )
        return null;
    }
    if (project.particleLayers)
      project.particleLayers = normalizeLayerIds(project.particleLayers);
    return project;
  } catch {
    return null;
  }
}

export function parseProject(raw: string) {
  try {
    return validateProject(JSON.parse(raw));
  } catch {
    return null;
  }
}

// Use the same serialization on both sides so a second save has the exact
// revision stored in D1, including defaults and normalized legacy settings.
export function savedProject(raw: string, name: string) {
  const project = parseProject(raw);
  if (!project) return null;
  // Legacy drafts may omit the ID. Always emit it first, as the schema does on reparse.
  delete project.portalID;
  return JSON.stringify({ portalID: name, ...project });
}
