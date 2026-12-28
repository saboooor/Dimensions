import { z } from '@qwik.dev/router';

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

// Validate the fields used to create geometry and form controls. Keep additional
// plugin settings that this editor version does not expose.
const projectSchema = z
  .object({
    portalID: z.string().optional(),
    data: z
      .object({
        Enable: z.boolean().optional(),
        'Portal.Frame.Material': material.optional(),
        'Portal.InsideMaterial': material.optional(),
        'Portal.LighterMaterial': z.string().optional(),
        'Portal.MinimumWidth': number.int().min(2).max(20).optional(),
        'Portal.MinimumHeight': number.int().min(3).max(20).optional(),
        'Options.TeleportDelay': number.nonnegative().optional(),
        'Options.EnableParticles': z.boolean().optional(),
        'Options.ExitPortal.Enable': z.boolean().optional(),
        'World.Name': z.string().optional(),
      })
      .passthrough(),
    addons: z.array(z.string()).default([]),
    particleLayers: z.array(layer).optional(),
    particleFreq: number.positive().optional(),
  })
  .passthrough();

export type PortalProject = z.infer<typeof projectSchema>;

export function validateProject(value: unknown) {
  try {
    const project = projectSchema.parse(value);
    for (const key of Object.keys(project.data)) {
      if (
        key
          .split('.')
          .some((part) =>
            ['__proto__', 'constructor', 'prototype'].includes(part)
          )
      )
        return null;
    }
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
