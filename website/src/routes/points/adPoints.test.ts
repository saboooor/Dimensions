import { expect } from 'vite-plus/test';
import { users } from '../../util/db';
import { test } from '../../util/testing/database';
import { claimAdPoints, toggleAds } from './adPoints';

test('only one simultaneous claim succeeds per UTC date', async ({ db }) => {
  await db.insert(users).values({ id: 'a', points: 25 });
  const claims = await Promise.all([
    claimAdPoints(db, 'a', '2026-12-01'),
    claimAdPoints(db, 'a', '2026-12-01'),
  ]);
  expect(claims.filter((c) => c.success)).toHaveLength(1);
  expect((await claimAdPoints(db, 'a', '2026-12-02')).success).toBe(true);
  expect((await claimAdPoints(db, 'a', '2026-12-01')).success).toBe(false);
  expect(await db.select().from(users)).toMatchObject([
    { points: 125, lastAdClaim: '2026-12-02' },
  ]);
});

test('ad penalties start at the third disable and cannot make balances negative', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 65 });
  for (let n = 0; n < 2; n++) {
    await toggleAds(db, 'a');
    expect((await claimAdPoints(db, 'a', '2026-12-01')).success).toBe(false);
    await toggleAds(db, 'a');
  }
  expect(await db.select().from(users)).toMatchObject([
    { points: 65, disabledAds: 2, enabledAds: 1 },
  ]);
  expect((await toggleAds(db, 'a')).message).toContain('50 points');
  await toggleAds(db, 'a');
  expect((await toggleAds(db, 'a')).message).toContain('15 points');
  expect(await db.select().from(users)).toMatchObject([
    { points: 0, disabledAds: 4, enabledAds: 0 },
  ]);
});

test('concurrent toggles see the current state and reject missing users', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 200, disabledAds: 3 });
  await Promise.all([toggleAds(db, 'a'), toggleAds(db, 'a')]);
  expect(await db.select().from(users)).toMatchObject([
    { points: 100, disabledAds: 4, enabledAds: 1 },
  ]);
  expect((await toggleAds(db, 'missing')).success).toBe(false);
  expect((await claimAdPoints(db, 'missing', '2026-12-01')).success).toBe(
    false
  );
});
