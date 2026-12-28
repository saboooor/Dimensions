import { expect } from 'vite-plus/test';
import { users } from '../../util/db';
import { test } from '../../util/testing/database';
import { claimAdPoints, pointsSummary, toggleAds } from './adPoints';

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

test('the dashboard quotes the actual cost and refuses stale or changed charges', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 20, disabledAds: 2 });
  expect(await pointsSummary(db, 'a')).toEqual({
    enabledAds: 1,
    disableCost: 20,
    points: 20,
    lastAdClaim: '0000-00-00',
  });
  const quote = { enabled: 1, cost: 20 };
  await claimAdPoints(db, 'a', '2026-12-01');
  expect((await toggleAds(db, 'a', quote)).success).toBe(false);
  expect((await toggleAds(db, 'a', { enabled: 1, cost: 0 })).success).toBe(
    false
  );
  expect(await pointsSummary(db, 'a')).toMatchObject({
    enabledAds: 1,
    disableCost: 50,
    points: 70,
  });
  expect(
    (await toggleAds(db, 'a', { enabled: 1, cost: 50 })).message
  ).toContain('50 points');
  expect(await pointsSummary(db, 'a')).toMatchObject({
    enabledAds: 0,
    disableCost: 0,
    points: 20,
  });
  expect((await toggleAds(db, 'a', { enabled: 0, cost: 0 })).success).toBe(
    true
  );
  expect(await pointsSummary(db, 'a')).toMatchObject({
    enabledAds: 1,
    disableCost: 20,
    points: 20,
  });
});

test('replaying the same form cannot undo an ad setting or spend twice', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 400, disabledAds: 3 });
  const submit = () => toggleAds(db, 'a', { enabled: 1, cost: 100 });
  const results = await Promise.all([submit(), submit()]);
  expect(results.filter((result) => result.success)).toHaveLength(1);
  expect(await pointsSummary(db, 'a')).toMatchObject({
    enabledAds: 0,
    points: 300,
    disableCost: 0,
  });
});
