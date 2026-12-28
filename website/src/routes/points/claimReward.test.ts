import { sql } from 'drizzle-orm';
import { expect } from 'vite-plus/test';
import {
  claimRequests,
  claimRewards,
  subscriptionCoupons,
  users,
} from '../../util/db';
import { test } from '../../util/testing/database';
import { claimListedReward, claimReward } from './claimReward';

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

test('missing, stale and forged prices never issue a coupon or spend points', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 500 });
  await db.insert(claimRewards).values(reward);
  for (const displayedPrice of [undefined, '0', '50', '150', 'bad']) {
    expect(
      (
        await claimListedReward(db, 'a', {
          rewardCode: reward.code,
          displayedPrice,
        })
      ).success
    ).toBe(false);
  }
  expect(await db.select().from(claimRequests)).toEqual([]);
  expect(await db.select().from(subscriptionCoupons)).toEqual([]);
  expect(await db.select().from(users)).toMatchObject([{ points: 500 }]);
  const claimed = await claimListedReward(db, 'a', {
    rewardCode: reward.code,
    displayedPrice: '100',
  });
  expect(claimed.success).toBe(true);
  expect(claimed.message).toContain('100 points');
  expect(await db.select().from(users)).toMatchObject([{ points: 400 }]);
});

test('a required reward prompt must contain more than whitespace', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', points: 200 });
  await db
    .insert(claimRewards)
    .values({ ...reward, inputPrompt: 'Server', requiresReview: 1 });
  const form = { rewardCode: reward.code, displayedPrice: '100' };
  expect(
    (await claimListedReward(db, 'a', { ...form, input: '  ' })).success
  ).toBe(false);
  expect(
    (await claimListedReward(db, 'a', { ...form, input: '  example.net  ' }))
      .success
  ).toBe(true);
  expect(await db.select().from(claimRequests)).toMatchObject([
    { input: 'example.net' },
  ]);
  expect(await db.select().from(users)).toMatchObject([{ points: 100 }]);
});
