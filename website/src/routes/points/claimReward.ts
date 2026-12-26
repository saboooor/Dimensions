import { and, eq, gte, sql } from 'drizzle-orm';
import {
  type AppDatabase,
  type ClaimReward,
  claimRequests,
  subscriptionCoupons,
  users,
} from '../../util/db';

export async function claimReward(
  db: AppDatabase,
  userId: string,
  reward: ClaimReward,
  input: string
) {
  if (!Number.isSafeInteger(reward.price) || reward.price < 0) return false;

  const eligible = and(eq(users.id, userId), gte(users.points, reward.price));
  const code =
    reward.requiresReview === 0
      ? `R-${crypto.randomUUID().replaceAll('-', '').slice(0, 12).toUpperCase()}`
      : null;

  // D1 executes a batch in one transaction. All inserts see the same eligibility
  // condition because the balance changes only in the last statement.
  const request = db
    .insert(claimRequests)
    .select(
      db
        .select({
          id: sql`null`.as('id'),
          user: users.id,
          type: sql`${reward.name}`.as('type'),
          status: sql`${code ? `Coupon: ${code}` : 'Pending Completion'}`.as(
            'status'
          ),
          input: sql`${input}`.as('input'),
        })
        .from(users)
        .where(eligible)
    )
    .returning({ id: claimRequests.id });

  const debit = db
    .update(users)
    .set({ points: sql`${users.points} - ${reward.price}` })
    .where(eligible);

  if (!code) {
    const [requests] = await db.batch([request, debit]);
    return requests.length === 1;
  }

  const coupon = db.insert(subscriptionCoupons).select(
    db
      .select({
        id: sql`null`.as('id'),
        isSubscription: sql`1`.as('isSubscription'),
        coupon: sql`${code}`.as('coupon'),
        period:
          sql`${reward.name.includes('1 Month') ? '30 days' : '7 days'}`.as(
            'period'
          ),
        uses: sql`1`.as('uses'),
        valid: sql`'0000-00-00'`.as('valid'),
        usedBy: sql`''`.as('usedBy'),
      })
      .from(users)
      .where(eligible)
  );
  const [requests] = await db.batch([request, coupon, debit]);
  return requests.length === 1;
}
