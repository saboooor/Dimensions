import { and, eq, lt, sql } from 'drizzle-orm';
import { type AppDatabase, users } from '../../util/db';

export async function claimAdPoints(
  db: AppDatabase,
  userId: string,
  today: string
) {
  const [claimed] = await db
    .update(users)
    .set({ points: sql`${users.points} + 50`, lastAdClaim: today })
    .where(
      and(
        eq(users.id, userId),
        eq(users.enabledAds, 1),
        lt(users.lastAdClaim, today)
      )
    )
    .returning({ id: users.id });
  if (claimed)
    return { success: true, message: 'Claimed 50 points for today!' };

  const user = await db
    .select({ enabled: users.enabledAds })
    .from(users)
    .where(eq(users.id, userId))
    .get();
  if (!user) return { success: false, message: 'User not found.' };
  return {
    success: false,
    message: user.enabled
      ? 'Already claimed points for today.'
      : 'You must enable ads to claim daily points.',
  };
}

// Both the dashboard and the update use the same capped cost.
const disableCost = sql<number>`case when ${users.enabledAds} = 1 and ${users.disabledAds} >= 2
  then min(max(0, ${users.points}), (${users.disabledAds} - 1) * 50) else 0 end`;

export function pointsSummary(db: AppDatabase, userId: string) {
  return db
    .select({
      points: users.points,
      enabledAds: users.enabledAds,
      lastAdClaim: users.lastAdClaim,
      disableCost,
    })
    .from(users)
    .where(eq(users.id, userId))
    .get();
}

export async function toggleAds(
  db: AppDatabase,
  userId: string,
  expected?: { enabled: number; cost: number }
) {
  const account = eq(users.id, userId);
  // An old or repeated submission must not reverse a newer choice or spend
  // a different amount than the dashboard displayed.
  const [[before], [after]] = await db.batch([
    db.select({ charge: disableCost }).from(users).where(account),
    db
      .update(users)
      .set({
        enabledAds: sql`1 - ${users.enabledAds}`,
        disabledAds: sql`${users.disabledAds} + ${users.enabledAds}`,
        // SQLite evaluates the right-hand sides against the old row.
        points: sql`${users.points} - (${disableCost})`,
      })
      .where(
        and(
          account,
          expected && eq(users.enabledAds, expected.enabled),
          expected && eq(disableCost, expected.cost)
        )
      )
      .returning({ enabled: users.enabledAds }),
  ]);
  if (!before) return { success: false, message: 'User not found.' };
  if (!after)
    return {
      success: false,
      message:
        'Your ad setting or the cost changed. Review the current cost and try again.',
    };
  const charge = before.charge;
  return {
    success: true,
    message: `Ads have been ${after.enabled ? 'enabled' : 'disabled'}.${charge ? ` Charged ${charge} points.` : ''}`,
  };
}
