import { type RequestHandler } from '@qwik.dev/router';
import { sql, eq, or } from 'drizzle-orm';
import { getDB, users } from '~/util/db';
import { choicesFor, readPreferences } from '~/util/cosmetics';

export const onGet: RequestHandler = async (requestEvent) => {
  const rawUuid = requestEvent.url.searchParams.get('ingameCosmetics') || '';
  const uuid = rawUuid.replace(/-/g, '').toLowerCase();

  const db = getDB();

  const user = uuid
    ? await db
        .select({
          rank: users.rank,
          username: users.username,
          minecraftAccount: users.minecraftAccount,
          ingameCosmetics: users.ingameCosmetics,
        })
        .from(users)
        .where(
          or(
            eq(users.minecraftAccount, rawUuid),
            eq(users.minecraftAccount, uuid),
            eq(sql`REPLACE(LOWER(${users.minecraftAccount}), '-', '')`, uuid)
          )
        )
        .get()
    : undefined;

  const choices = user ? await choicesFor(db, user) : [];
  requestEvent.json(200, readPreferences(choices, user?.ingameCosmetics));
};
