import { validPortalName } from './project';
import { z } from '@qwik.dev/router';
import { and, eq } from 'drizzle-orm';
import { isAdmin } from '../../util/auth';
import { type AppDatabase, userPortals, users } from '../../util/db';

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

export function parseProject(raw: string) {
  try {
    const project = projectSchema.parse(JSON.parse(raw));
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
    return project;
  } catch {
    return null;
  }
}

export function parsePortalId(raw: string | null) {
  if (raw === null) return 0;
  const id = Number(raw);
  return /^\d+$/.test(raw) && Number.isSafeInteger(id) && id > 0 ? id : null;
}

export async function loadPortal(db: AppDatabase, id: number, viewer?: string) {
  const row = await db
    .select({
      maker: userPortals.maker,
      portalID: userPortals.portalID,
      data: userPortals.data,
      public: userPortals.public,
    })
    .from(userPortals)
    .where(eq(userPortals.id, id))
    .get();
  if (!row || row.public === 1 || (viewer && row.maker === viewer)) return row;
  if (!viewer) return;
  const user = await db
    .select({ rank: users.rank })
    .from(users)
    .where(eq(users.id, viewer))
    .get();
  return isAdmin(user) ? row : undefined;
}

export async function savePortal(
  db: AppDatabase,
  viewer: string,
  id: number,
  form: FormData
) {
  const raw = form.get('savePortal');
  const name = form.get('portalID');
  const image = form.get('portalIMG');
  const project = typeof raw === 'string' && parseProject(raw);
  if (!project || typeof name !== 'string' || !validPortalName(name))
    return null;

  const source = id ? await loadPortal(db, id, viewer) : undefined;
  if (id && (!source || !parseProject(source.data))) return null;

  const values = {
    portalID: name,
    data: JSON.stringify({ ...project, portalID: name }),
    img:
      typeof image === 'string' && image.startsWith('data:image/png;base64,')
        ? image
        : undefined,
  };
  if (source?.maker === viewer) {
    // A stale browser tab must not overwrite a newer saved design.
    const original = form.get('original');
    if (original !== null && original !== source.data) return null;
    const [updated] = await db
      .update(userPortals)
      .set(values)
      .where(
        and(
          eq(userPortals.id, id),
          eq(userPortals.maker, viewer),
          eq(userPortals.data, source.data)
        )
      )
      .returning({ id: userPortals.id });
    return updated?.id ?? null;
  }

  const [created] = await db
    .insert(userPortals)
    .values({ ...values, img: values.img ?? '', maker: viewer, public: 0 })
    .returning({ id: userPortals.id });
  return created.id;
}
