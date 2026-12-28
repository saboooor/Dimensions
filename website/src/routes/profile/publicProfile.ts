import { and, eq, sql } from 'drizzle-orm';
import { choicesFor, readPreferences } from '../../util/cosmetics';
import { type AppDatabase, badges, userPortals, users } from '../../util/db';

function badgeIds(raw: string): number[] {
  try {
    const ids: unknown = JSON.parse(raw);
    if (Array.isArray(ids))
      return ids.filter((id): id is number => typeof id === 'number');
  } catch {
    // A corrupt badge list should not hide the public profile.
  }
  return [];
}

export async function publicProfile(db: AppDatabase, id: string) {
  const row = await db
    .select({
      id: users.id,
      username: users.username,
      rank: users.rank,
      profileImage: users.profileImage,
      minecraftLinked: sql`${users.minecraftAccount} <> ''`.mapWith(Boolean),
      earned: users.badges,
    })
    .from(users)
    .where(eq(users.id, id))
    .get();
  if (!row) return null;

  const { earned, ...profileUser } = row;
  return {
    profileUser,
    ...(await profileCollections(db, id, earned, 'public')),
  };
}

export async function ownProfile(db: AppDatabase, id: string) {
  const row = await db
    .select({
      id: users.id,
      username: users.username,
      rank: users.rank,
      profileImage: users.profileImage,
      discordAccount: users.discordAccount,
      minecraftAccount: users.minecraftAccount,
      paypalVerified: sql`${users.verifiedPaypal} <> ''`.mapWith(Boolean),
      earned: users.badges,
      preferences: users.ingameCosmetics,
    })
    .from(users)
    .where(eq(users.id, id))
    .get();
  if (!row) return null;

  const { earned, preferences, ...profileUser } = row;
  const [collections, availableCosmetics] = await Promise.all([
    profileCollections(db, id, earned, 'owner'),
    choicesFor(db, profileUser),
  ]);
  return {
    profileUser,
    ...collections,
    availableCosmetics,
    userPreferences: readPreferences(availableCosmetics, preferences),
  };
}

async function profileCollections(
  db: AppDatabase,
  id: string,
  earned: string,
  visibility: 'owner' | 'public'
) {
  const [badgeList, portals] = await db.batch([
    db.select().from(badges),
    db
      .select({
        id: userPortals.id,
        portalID: userPortals.portalID,
        img: userPortals.img,
        public: userPortals.public,
        likesCount: sql<number>`case when json_valid(${userPortals.liked})
        then json_array_length(${userPortals.liked}) else 0 end`.as(
          'likesCount'
        ),
      })
      .from(userPortals)
      .where(
        and(
          eq(userPortals.maker, id),
          visibility === 'owner' ? undefined : eq(userPortals.public, 1)
        )
      )
      .orderBy(userPortals.id),
  ]);
  const byId = new Map(badgeList.map((badge) => [badge.id, badge]));
  const userBadges = badgeIds(earned)
    .map((badgeId) => byId.get(badgeId))
    .filter((badge) => badge !== undefined);
  return { userBadges, portals };
}

export type PortalSummary = Awaited<
  ReturnType<typeof profileCollections>
>['portals'][number];
