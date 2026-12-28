import { and, eq, notExists, sql } from 'drizzle-orm';
import { type AppDatabase, users } from '../../util/db';

function eligible(db: AppDatabase, userId: string, transactionId: string) {
  const used = db
    .select({ id: users.id })
    .from(users)
    .where(sql`${users.verifiedPaypal} = ${transactionId} collate nocase`);
  return and(
    eq(users.id, userId),
    eq(users.verifiedPaypal, ''),
    notExists(used)
  );
}

// Avoid contacting PayPal when the account or receipt is already linked.
export async function canClaimPurchase(
  db: AppDatabase,
  userId: string,
  transactionId: string
) {
  const user = await db
    .select({ id: users.id })
    .from(users)
    .where(eligible(db, userId, transactionId))
    .get();
  return !!user;
}

// Payment verification can take seconds. Decide ownership and rank together
// at write time so two callers cannot both spend the same receipt.
export async function claimVerifiedPurchase(
  db: AppDatabase,
  userId: string,
  transactionId: string
) {
  if (!transactionId.trim()) return false;
  const [linked] = await db
    .update(users)
    .set({
      verifiedPaypal: transactionId,
      rank: sql`case when lower(trim(${users.rank})) in ('', 'member','default','user','free','guest')
       then 'Supporter' else ${users.rank} end`,
    })
    .where(eligible(db, userId, transactionId))
    .returning({ id: users.id });
  return !!linked;
}
