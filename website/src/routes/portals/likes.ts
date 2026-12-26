import { and, eq, or, sql } from 'drizzle-orm';
import { type AppDatabase, userPortals } from '../../util/db';

export async function togglePortalLike(
  db: AppDatabase,
  portalId: number,
  userId: string,
  admin: boolean
) {
  // Evaluate the toggle against the row being written so concurrent viewers
  // cannot replace each other's likes with an older snapshot.
  const valid = sql`case when json_valid(${userPortals.liked}) then ${userPortals.liked} else '[]' end`;
  const list = sql`case when json_type(${valid}) = 'array' then ${valid} else '[]' end`;
  const mine = sql`cast(value as text) = ${userId}`;
  const [portal] = await db
    .update(userPortals)
    .set({
      liked: sql`case
      when exists (select 1 from json_each(${list}) where ${mine})
      then (select json_group_array(value) from json_each(${list}) where not (${mine}))
      else json_insert(${list}, '$[#]', ${userId}) end`,
    })
    .where(
      and(
        eq(userPortals.id, portalId),
        admin
          ? undefined
          : or(eq(userPortals.public, 1), eq(userPortals.maker, userId))
      )
    )
    .returning({ liked: userPortals.liked });
  if (!portal) return null;

  const liked = JSON.parse(portal.liked) as (string | number)[];
  return {
    isLiked: liked.some((id) => String(id) === userId),
    likesCount: liked.length,
  };
}
