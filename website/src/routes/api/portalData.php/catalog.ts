import { and, eq, or, sql } from 'drizzle-orm';
import {
  type AppDatabase,
  minecraftUuid,
  userPortals,
  users,
} from '../../../util/db';

export function listDownloads(
  db: AppDatabase,
  rawUuid: string,
  viewerId?: string
) {
  // A Minecraft UUID selects a linked account. Only its signed-in owner
  // can include private records in the download catalog.
  const uuid = rawUuid.replaceAll('-', '').toLowerCase();
  const own =
    viewerId && uuid
      ? and(
          eq(userPortals.maker, viewerId),
          eq(minecraftUuid(users.minecraftAccount), uuid)
        )
      : undefined;
  return db
    .select({
      id: userPortals.id,
      portalID: userPortals.portalID,
      data: userPortals.data,
      creator: users.username,
      likes: sql<number>`case when json_valid(${userPortals.liked})
        then json_array_length(${userPortals.liked}) else 0 end`,
    })
    .from(userPortals)
    .leftJoin(users, eq(users.id, userPortals.maker))
    .where(or(eq(userPortals.public, 1), own));
}
