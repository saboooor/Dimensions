import { validPortalName } from './project';
import { parseProject, savedProject } from './projectSchema';
import { and, eq } from 'drizzle-orm';
import { isAdmin } from '../../util/auth';
import { type AppDatabase, userPortals, users } from '../../util/db';

export { parseProject, type PortalProject } from './projectSchema';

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
  if (
    typeof raw !== 'string' ||
    typeof name !== 'string' ||
    !validPortalName(name)
  )
    return null;
  const data = savedProject(raw, name);
  if (!data) return null;

  const source = id ? await loadPortal(db, id, viewer) : undefined;
  if (id && (!source || !parseProject(source.data))) return null;

  const values = {
    portalID: name,
    data,
    img:
      typeof image === 'string' && image.startsWith('data:image/png;base64,')
        ? image
        : undefined,
  };
  // The signed-in account may have changed since the editor opened.
  const mode = form.get('saveMode');
  if (source?.maker === viewer) {
    if (mode === 'copy') return null;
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

  if (mode === 'update') return null;
  const [created] = await db
    .insert(userPortals)
    .values({ ...values, img: values.img ?? '', maker: viewer, public: 0 })
    .returning({ id: userPortals.id });
  return created.id;
}
