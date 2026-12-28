import { sql } from 'drizzle-orm';
import { expect } from 'vite-plus/test';
import { subscriptionCoupons as coupons, users } from '../../util/db';
import { test } from '../../util/testing/database';
import { couponIsCurrent, redeemPoints } from './redeemPoints';

const code = { coupon: 'gift', period: '50', isSubscription: 0, uses: 1 };

test('a date-only expiry includes the entire final day in UTC', () => {
  const midnight = Date.parse('2028-03-01T00:00:00Z');
  expect(couponIsCurrent('2028-02-29', midnight - 1)).toBe(true);
  expect(couponIsCurrent('2028-02-29', midnight)).toBe(false);
  expect(couponIsCurrent('2028-02-30', midnight)).toBe(false);
  expect(couponIsCurrent('invalid', midnight)).toBe(false);
  expect(couponIsCurrent('0000-00-00', midnight)).toBe(true);
});

test('legacy coupon timestamps retain their exact expiry and offset', () => {
  const instant = Date.parse('2027-03-12T18:00:00Z');
  const expiry = '2027-03-12T13:00:00-05:00';
  expect(couponIsCurrent(expiry, instant)).toBe(true);
  expect(couponIsCurrent(expiry, instant + 1)).toBe(false);
});

test('the last use credits only one account', async ({ db }) => {
  await db.insert(users).values([{ id: 'first' }, { id: 'second' }]);
  const [gift] = await db.insert(coupons).values(code).returning();
  const results = await Promise.all(
    ['first', 'second'].map((id) => redeemPoints(db, id, gift))
  );
  expect(results.filter((result) => result.success)).toHaveLength(1);
  const balances = await db
    .select({ id: users.id, points: users.points })
    .from(users);
  const winner = balances.find((user) => user.points === 50);
  expect(winner).toBeDefined();
  expect(balances.reduce((n, user) => n + user.points, 0)).toBe(50);
  expect(await db.select().from(coupons)).toMatchObject([
    { uses: 0, usedBy: `!${winner?.id}!` },
  ]);
});

test('unlimited coupons still credit each account once and preserve other credits', async ({
  db,
}) => {
  await db.insert(users).values([{ id: 'a', points: 1 }, { id: 'b' }]);
  const [initial, extra] = await db
    .insert(coupons)
    .values([
      { ...code, uses: -1 },
      { ...code, coupon: 'extra' },
    ])
    .returning();
  const results = await Promise.all([
    redeemPoints(db, 'a', initial),
    redeemPoints(db, 'a', initial),
    redeemPoints(db, 'b', initial),
    redeemPoints(db, 'a', extra),
  ]);
  expect(results.filter((result) => result.success)).toHaveLength(3);
  expect(
    await db.select({ points: users.points }).from(users).orderBy(users.id)
  ).toEqual([{ points: 101 }, { points: 50 }]);
  const [gift] = await db.select().from(coupons).orderBy(coupons.id);
  expect(gift.uses).toBe(-1);
  expect(gift.usedBy).toContain('!a!');
  expect(gift.usedBy).toContain('!b!');
});

test('invalid rewards and missing accounts do not consume a use', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a' });
  const [gift, ...invalid] = await db
    .insert(coupons)
    .values([
      code,
      { ...code, coupon: 'expired', valid: '2000-01-01' },
      { ...code, coupon: 'sub', isSubscription: 1 },
      { ...code, coupon: 'negative', period: '-20' },
      { ...code, coupon: 'broken', period: '10 days' },
    ])
    .returning();
  for (const coupon of [...invalid, undefined]) {
    expect((await redeemPoints(db, 'a', coupon)).success).toBe(false);
  }
  expect((await redeemPoints(db, 'missing', gift)).success).toBe(false);
  expect(
    (await db.select().from(coupons)).every((c) => c.uses === 1 && !c.usedBy)
  ).toBe(true);
});

test('a coupon write failure rolls back the point credit', async ({ db }) => {
  await db.insert(users).values({ id: 'a' });
  const [gift] = await db.insert(coupons).values(code).returning();
  await db.run(sql`CREATE TRIGGER reject_coupon BEFORE UPDATE ON subscription_coupons
    BEGIN SELECT RAISE(ABORT, 'failed update'); END`);
  await expect(redeemPoints(db, 'a', gift)).rejects.toThrow();
  expect(await db.select({ points: users.points }).from(users)).toEqual([
    { points: 0 },
  ]);
});
