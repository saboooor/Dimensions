import { and, eq, sql } from 'drizzle-orm';
import { type AppDatabase, userPortals } from '../../util/db';

export async function changeVisibility(
  db: AppDatabase,
  owner: string,
  portalId: number,
  requested: FormDataEntryValue | null
) {
  if (requested !== null && requested !== '1' && requested !== '0') return null;
  // Older forms only supplied togglePublic. The new control sends the desired
  // state so a repeated request has the same result.
  const visibility =
    requested === null
      ? sql`case when ${userPortals.public} = 1 then 0 else 1 end`
      : Number(requested);
  const [updated] = await db
    .update(userPortals)
    .set({ public: visibility })
    .where(and(eq(userPortals.id, portalId), eq(userPortals.maker, owner)))
    .returning({ public: userPortals.public });
  return updated?.public ?? null;
}
