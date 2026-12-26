import { and, eq } from 'drizzle-orm';
import { type AppDatabase, users } from '../../util/db';

export async function unlinkMinecraft(
  db: AppDatabase,
  userId: string | undefined,
  expected: string
) {
  if (!userId || !expected) return false;
  // The account may have been replaced since the confirmation page was opened.
  const [changed] = await db
    .update(users)
    .set({ minecraftAccount: '' })
    .where(and(eq(users.id, userId), eq(users.minecraftAccount, expected)))
    .returning({ id: users.id });
  return !!changed;
}
