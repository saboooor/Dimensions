import { and, eq, ne, notExists } from 'drizzle-orm';
import { type AppDatabase, users } from '../../util/db';

export async function changeUsername(
  db: AppDatabase,
  userId: string,
  username: string
) {
  // Check availability in the same statement that claims the name.
  const taken = db
    .select({ id: users.id })
    .from(users)
    .where(and(eq(users.username, username), ne(users.id, userId)));
  const [updated] = await db
    .update(users)
    .set({ username })
    .where(and(eq(users.id, userId), notExists(taken)))
    .returning({ id: users.id });
  return !!updated;
}
