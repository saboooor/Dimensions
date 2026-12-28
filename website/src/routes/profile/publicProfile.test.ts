import { sql } from 'drizzle-orm';
import { expect } from 'vite-plus/test';
import { badges, userPortals, users } from '../../util/db';
import { test } from '../../util/testing/database';
import { ownProfile, publicProfile } from './publicProfile';

test('visitors get public display fields, badges and counts only', async ({
  db,
}) => {
  await db.insert(users).values({
    id: 'creator',
    username: 'Builder',
    email: 'private@example.test',
    discordAccount: 'private-discord',
    minecraftAccount: 'private-minecraft',
    verifiedPaypal: 'private-paypal',
    badges: '[1,999]',
  });
  await db.insert(badges).values({
    id: 1,
    name: 'Builder',
    icon: 'icon',
    description: 'Builds portals',
  });
  const portal = {
    maker: 'creator',
    portalID: 'Gate',
    data: 'private-data',
    img: '/gate.png',
    public: 1,
    liked: '["private-person", 23]',
  };
  await db
    .insert(userPortals)
    .values([
      portal,
      { ...portal, public: 0 },
      { ...portal, maker: 'someone-else' },
    ]);
  const result = await publicProfile(db, 'creator');
  expect(result?.profileUser).toEqual({
    id: 'creator',
    username: 'Builder',
    rank: '',
    profileImage: '',
    minecraftLinked: true,
  });
  expect(result?.userBadges).toMatchObject([{ name: 'Builder' }]);
  expect(result?.portals).toEqual([
    { id: 1, portalID: 'Gate', img: '/gate.png', public: 1, likesCount: 2 },
  ]);
  expect(JSON.stringify(result)).not.toContain('private');
});

test('missing users, unlinked accounts and legacy malformed data are handled', async ({
  db,
}) => {
  expect(await publicProfile(db, 'missing')).toBeNull();
  await db.insert(users).values({ id: 'a', badges: 'broken' });
  await db.insert(userPortals).values({
    maker: 'a',
    portalID: 'Gate',
    data: '',
    img: '',
    public: 1,
    liked: 'broken',
  });
  const profile = await publicProfile(db, 'a');
  expect(profile?.profileUser.minecraftLinked).toBe(false);
  expect(profile?.userBadges).toEqual([]);
  expect(profile?.portals[0].likesCount).toBe(0);
});

test('owners see their private portals and counts without configurations, receipts or voter IDs', async ({
  db,
}) => {
  expect(await ownProfile(db, 'owner')).toBeNull();
  await db.insert(users).values({
    id: 'owner',
    username: 'Builder',
    badges: '[7,"bad",404]',
    verifiedPaypal: 'secret-purchase',
    discordAccount: 'self',
    minecraftAccount: 'mc',
    ingameCosmetics: '{"onPortalTick":"FLAME"}',
  });
  await db
    .insert(badges)
    .values({ id: 7, name: 'Member', description: 'Joined', icon: 'icon' });
  const portal = {
    maker: 'owner',
    portalID: 'Gate',
    data: 'secret-yaml',
    img: '',
    public: 0,
    liked: '["secret-user"]',
  };
  await db
    .insert(userPortals)
    .values([
      portal,
      { ...portal, public: 1, liked: '"not a list"' },
      { ...portal, liked: 'broken' },
      { ...portal, maker: 'other' },
    ]);
  const result = await ownProfile(db, 'owner');
  expect(result?.profileUser).toMatchObject({
    paypalVerified: true,
    discordAccount: 'self',
    minecraftAccount: 'mc',
  });
  expect(result?.userBadges.map((b) => b.id)).toEqual([7]);
  expect(result?.portals.map((p) => [p.id, p.public, p.likesCount])).toEqual([
    [1, 0, 1],
    [2, 1, 0],
    [3, 0, 0],
  ]);
  expect(result?.userPreferences.onPortalTick).toBe('NOTHING');
  expect(JSON.stringify(result)).not.toContain('secret');
  expect((await publicProfile(db, 'owner'))?.portals.map((p) => p.id)).toEqual([
    2,
  ]);
});

test('creator profiles can read portals in ID order without scanning other creators', async ({
  db,
}) => {
  const plan = await db.all<{ detail: string }>(sql`explain query plan
    select id, portalID, img, public, liked from ${userPortals}
    where ${userPortals.maker} = ${'creator'} and ${userPortals.public} = 1
    order by ${userPortals.id}`);
  expect(plan.some((row) => row.detail.includes('user_portals_maker'))).toBe(
    true
  );
  expect(plan.some((row) => row.detail.includes('TEMP B-TREE'))).toBe(false);
});
