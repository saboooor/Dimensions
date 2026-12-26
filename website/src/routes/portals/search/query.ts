import { and, desc, eq, lt, or, sql } from 'drizzle-orm';
import { isAdmin } from '../../../util/auth';
import { type AppDatabase, userPortals, users } from '../../../util/db';

export const queryLimit = 80;
const pageSize = 12;

export async function searchPortals(
  db: AppDatabase,
  params: URLSearchParams,
  viewerId?: string
) {
  const query = params.get('q')?.trim() ?? '';
  const cursor = params.get('before');
  const before = Number(cursor);
  if (
    !query ||
    query.length > queryLimit ||
    query.includes('\0') ||
    (cursor !== null &&
      (!/^[1-9]\d*$/.test(cursor) || !Number.isSafeInteger(before)))
  ) {
    return null;
  }

  const viewer =
    params.get('showAll') === 'true' && viewerId
      ? await db
          .select({ rank: users.rank })
          .from(users)
          .where(eq(users.id, viewerId))
          .get()
      : null;
  const showAll = isAdmin(viewer);
  const visible = showAll
    ? undefined
    : or(
        eq(userPortals.public, 1),
        viewerId ? eq(userPortals.maker, viewerId) : undefined
      );

  // instr treats '%' and '_' in names as ordinary characters.
  const rows = await db
    .select({
      id: userPortals.id,
      name: userPortals.portalID,
      public: userPortals.public,
      creator: users.username,
    })
    .from(userPortals)
    .leftJoin(users, eq(users.id, userPortals.maker))
    .where(
      and(
        visible,
        cursor ? lt(userPortals.id, before) : undefined,
        or(
          sql`instr(lower(${userPortals.portalID}), lower(${query})) > 0`,
          sql`instr(lower(${users.username}), lower(${query})) > 0`
        )
      )
    )
    .orderBy(desc(userPortals.id))
    .limit(pageSize + 1);

  const matches = rows.slice(0, pageSize);
  const link = (id?: number) => {
    const search = new URLSearchParams({ q: query });
    if (showAll) search.set('showAll', 'true');
    if (id) search.set('before', String(id));
    return `/portals/search/?${search}`;
  };
  return {
    query,
    showAll,
    matches,
    first: cursor ? link() : null,
    next: rows.length > pageSize ? link(matches[pageSize - 1].id) : null,
  };
}
