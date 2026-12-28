import { and, eq, exists, gt, or, sql } from 'drizzle-orm';
import {
  type AppDatabase,
  type SubscriptionCoupon,
  subscriptionCoupons as coupons,
  users,
} from '../../util/db';

// Admin date inputs specify the last valid UTC day. Older timestamps still
// identify a precise instant, and the database sentinel means no expiry.
export function couponIsCurrent(valid: string, now: number) {
  if (valid === '0000-00-00') return true;
  const expiry = Date.parse(valid);
  if (!Number.isFinite(expiry)) return false;
  if (!/^\d{4}-\d{2}-\d{2}$/.test(valid)) return now <= expiry;
  return (
    new Date(expiry).toISOString().slice(0, 10) === valid &&
    now < expiry + 86_400_000
  );
}

export async function redeemPoints(
  db: AppDatabase,
  userId: string,
  coupon: SubscriptionCoupon | undefined
) {
  const invalid = {
    success: false,
    message: 'Invalid, expired, or already used code.',
  };
  if (!coupon || coupon.isSubscription !== 0) return invalid;

  if (!couponIsCurrent(coupon.valid, Date.now())) {
    return { success: false, message: 'This promo code has expired.' };
  }
  if (coupon.uses === 0) {
    return {
      success: false,
      message: 'This promo code has reached its maximum uses.',
    };
  }

  const points = Number(coupon.period);
  if (!Number.isSafeInteger(points) || points <= 0) return invalid;

  // Recheck the terms and remaining uses in the batch. A competing request
  // may have used this code after the lookup above.
  const marker = `!${userId}!`;
  const eligible = and(
    eq(coupons.id, coupon.id),
    eq(coupons.coupon, coupon.coupon),
    eq(coupons.isSubscription, 0),
    eq(coupons.period, coupon.period),
    eq(coupons.valid, coupon.valid),
    or(eq(coupons.uses, -1), gt(coupons.uses, 0)),
    sql`instr(${coupons.usedBy}, ${marker}) = 0`
  );
  const recipient = eq(users.id, userId);
  const [credited] = await db.batch([
    db
      .update(users)
      .set({ points: sql`${users.points} + ${points}` })
      .where(
        and(
          recipient,
          exists(db.select({ id: coupons.id }).from(coupons).where(eligible))
        )
      )
      .returning({ id: users.id }),
    db
      .update(coupons)
      .set({
        uses: sql`case when ${coupons.uses} = -1 then -1 else ${coupons.uses} - 1 end`,
        usedBy: sql`${coupons.usedBy} || ${marker}`,
      })
      .where(
        and(
          eligible,
          exists(db.select({ id: users.id }).from(users).where(recipient))
        )
      ),
  ]);
  if (!credited.length) return invalid;
  return {
    success: true,
    message: `Successfully claimed ${points.toLocaleString()} points!`,
  };
}
