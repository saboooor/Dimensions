import { expect } from 'vite-plus/test';
import { badges, userPortals, users } from '../../util/db';
import { test } from '../../util/testing/database';
import { publicProfile } from './publicProfile';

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
