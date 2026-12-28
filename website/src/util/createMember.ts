import type { AdapterUser } from '@auth/qwik/adapters';
import { type AppDatabase, users } from './db';

// Auth.js passes the provider's username through to the Drizzle adapter.
// A local rename may already have claimed it. Only a username conflict
// permits a retry, never an email or account identity conflict.
export async function createMember(
  db: AppDatabase,
  {
    name,
    email,
    emailVerified,
    image,
    username,
  }: AdapterUser & { username?: string }
) {
  const preferred = username?.trim();
  const base = preferred || 'Member';
  for (let attempt = 0; attempt < 3; attempt++) {
    const handle =
      preferred && attempt === 0
        ? preferred
        : `${base.replace(/[^a-zA-Z0-9_]/g, '_').slice(0, 23)}_${crypto.randomUUID().slice(0, 8)}`;
    const created = await db
      .insert(users)
      .values({ name, email, emailVerified, image, username: handle })
      .onConflictDoNothing({ target: users.username })
      .returning()
      .get();
    if (created) return { ...created, email };
  }
  throw new Error('Could not allocate an available username.');
}
