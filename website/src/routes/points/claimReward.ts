import { and, eq, gte, sql } from 'drizzle-orm';
import {
  type AppDatabase,
  type ClaimReward,
  claimRequests,
  claimRewards,
  subscriptionCoupons,
  users,
} from '../../util/db';

export async function claimListedReward(
  db: AppDatabase,
  userId: string,
  form: { rewardCode: string; displayedPrice?: string; input?: string }
) {
  const reward = await db.query.claimRewards.findFirst({
    where: eq(claimRewards.code, form.rewardCode),
  });
  if (!reward)
    return { success: false, message: 'This reward is unavailable.' };
  // The submitted price only confirms what the buyer saw. Debit the amount
  // from the same database row used to describe and issue the reward.
  if (form.displayedPrice !== String(reward.price))
    return {
      success: false,
      message: 'The price changed. Review the current price and try again.',
    };
  const input = form.input?.trim() ?? '';
  if (reward.inputPrompt && !input)
    return { success: false, message: 'Fill in the required reward details.' };
  if (!(await claimReward(db, userId, reward, input)))
    return {
      success: false,
      message: 'Not enough points to claim this reward.',
    };
  const next =
    reward.requiresReview === 0
      ? 'Your coupon appears in the claim history below.'
      : 'Your request is awaiting review.';
  return {
    success: true,
    message: `Claimed ${reward.name} for ${reward.price} points. ${next}`,
  };
}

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
