import { sql } from 'drizzle-orm';
import { expect } from 'vite-plus/test';
import { claimRequests, subscriptionCoupons, users } from '../../util/db';
import { test } from '../../util/testing/database';
import { claimReward } from './claimReward';

const reward = {
  id: 1,
  code: 'prem',
  name: 'Premium 1 Month',
  type: 'Subscription',
  inputPrompt: null,
  price: 100,
  requiresReview: 0,
};

test('only one simultaneous claim can spend the last 100 points', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 100 });
  const results = await Promise.all([
    claimReward(db, 'a', reward, ''),
    claimReward(db, 'a', reward, ''),
  ]);
  expect(results.filter(Boolean)).toHaveLength(1);
  const coupons = await db.select().from(subscriptionCoupons);
  expect(coupons).toHaveLength(1);
  expect(coupons[0]).toMatchObject({
    uses: 1,
    period: '30 days',
    isSubscription: 1,
  });
  expect(await db.select().from(claimRequests)).toEqual([
    expect.objectContaining({
      user: 'a',
      status: `Coupon: ${coupons[0].coupon}`,
    }),
  ]);
  expect(await db.select({ points: users.points }).from(users)).toEqual([
    { points: 0 },
  ]);
});

test('reviewed rewards record input without issuing a coupon', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 200 });
  expect(await claimReward(db, 'missing', reward, '')).toBe(false);
  expect(await claimReward(db, 'a', { ...reward, price: -1 }, '')).toBe(false);
  expect(
    await claimReward(db, 'a', { ...reward, requiresReview: 1 }, 'server')
  ).toBe(true);
  expect(await db.select().from(subscriptionCoupons)).toHaveLength(0);
  expect(await db.select().from(claimRequests)).toEqual([
    expect.objectContaining({ input: 'server', status: 'Pending Completion' }),
  ]);
  expect(await db.select({ points: users.points }).from(users)).toEqual([
    { points: 100 },
  ]);
});

test('a failed debit rolls back the request and coupon', async ({ db }) => {
  await db.insert(users).values({ id: 'a', points: 100 });
  await db.run(sql`CREATE TRIGGER fail_debit BEFORE UPDATE OF points ON user
    BEGIN SELECT RAISE(ABORT, 'failed debit'); END`);
  await expect(claimReward(db, 'a', reward, '')).rejects.toThrow();
  expect(await db.select().from(subscriptionCoupons)).toHaveLength(0);
  expect(await db.select().from(claimRequests)).toHaveLength(0);
  expect(await db.select({ points: users.points }).from(users)).toEqual([
    { points: 100 },
  ]);
});
