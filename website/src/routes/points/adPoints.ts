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

export async function toggleAds(db: AppDatabase, userId: string) {
  const account = eq(users.id, userId);
  // Both statements run in one transaction. The difference reports the actual
  // charge when a user's balance is below the nominal penalty.
  const [[before], [after]] = await db.batch([
    db.select({ points: users.points }).from(users).where(account),
    db
      .update(users)
      .set({
        enabledAds: sql`1 - ${users.enabledAds}`,
        disabledAds: sql`${users.disabledAds} + ${users.enabledAds}`,
        // SQLite evaluates the right-hand sides against the old row.
        points: sql`case when ${users.enabledAds} = 1 and ${users.disabledAds} >= 2
          then max(0, ${users.points} - (${users.disabledAds} - 1) * 50)
          else ${users.points} end`,
      })
      .where(account)
      .returning({ enabled: users.enabledAds, points: users.points }),
  ]);
  if (!after) return { success: false, message: 'User not found.' };

  const charge = before.points - after.points;
  return {
    success: true,
    message: `Ads have been ${after.enabled ? 'enabled' : 'disabled'}.${charge ? ` Charged ${charge} points.` : ''}`,
  };
}
