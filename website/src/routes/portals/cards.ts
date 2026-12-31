import { and, desc, eq, lt, or, sql } from 'drizzle-orm';
import { type AppDatabase, userPortals, users } from '../../util/db';

const pageSize = 8;

type CardPage = number | { before: number };

// Older API clients use numbered pages. The gallery follows the last visible
// card so inserts and deletions ahead of it cannot shift the next page.
export function parsePage(
  input: string | null,
  before: string | null = null
): CardPage | null {
  if (before !== null) {
    const id = Number(before);
    return input === null &&
      /^[1-9]\d*$/.test(before) &&
      Number.isSafeInteger(id)
      ? { before: id }
      : null;
  }
  if (input === null) return 1;
  if (!/^\d+$/.test(input)) return null;
  const page = Number(input);
  return page > 0 && Number.isSafeInteger(page * pageSize) ? page : null;
}

export async function listPortalCards(
  db: AppDatabase,
  page: CardPage,
  viewerId?: string,
  includePrivate = false
) {
  const visible = or(
    eq(userPortals.public, 1),
    viewerId ? eq(userPortals.maker, viewerId) : undefined
  );
  // Older records can contain invalid JSON, non-arrays, or numeric user IDs.
  const valid = sql`case when json_valid(${userPortals.liked}) then ${userPortals.liked} else '[]' end`;
  const rows = await db
    .select({
      id: userPortals.id,
      portalID: userPortals.portalID,
      maker: userPortals.maker,
      creator: sql<string>`coalesce(nullif(${users.username}, ''), 'Unknown')`,
      img: userPortals.img,
      public: userPortals.public,
      likesCount: sql<number>`json_array_length(${valid})`,
      isLiked: (viewerId
        ? sql`json_type(${valid}) = 'array' and exists (
            select 1 from json_each(${valid}) where cast(value as text) = ${viewerId}
          )`
        : sql`0`
      ).mapWith(Boolean),
    })
    .from(userPortals)
    .leftJoin(users, eq(users.id, userPortals.maker))
    .where(
      and(
        includePrivate ? undefined : visible,
        typeof page === 'number' ? undefined : lt(userPortals.id, page.before)
      )
    )
    .orderBy(desc(userPortals.id))
    .offset(typeof page === 'number' ? (page - 1) * pageSize : 0)
    .limit(pageSize + 1);

  return { portals: rows.slice(0, pageSize), hasMore: rows.length > pageSize };
}
