import { type RequestHandler } from '@qwik.dev/router';
import { eq } from 'drizzle-orm';
import { getDB, users } from '~/util/db';
import type { Session } from '@auth/qwik';
import { discordLink } from './discord';

export const onGet: RequestHandler = async (requestEvent) => {
  const { url, redirect, env, sharedMap } = requestEvent;
  const code = url.searchParams.get('code');
  const session = sharedMap.get('session') as Session | undefined;
  const userId = session?.user?.id;

  if (!userId) {
    throw redirect(302, '/login/');
  }

  if (!code?.trim()) {
    throw redirect(302, '/profile/?error=discord_no_code');
  }

  let linked = false;
  try {
    const account = await discordLink(code, {
      clientId: env.get('AUTH_DISCORD_ID'),
      clientSecret: env.get('AUTH_DISCORD_SECRET'),
      redirectUri: env.get('DISCORD_REDIRECT_URI'),
    });
    if (account) {
      const [row] = await getDB()
        .update(users)
        .set({ discordAccount: account })
        .where(eq(users.id, userId))
        .returning({ id: users.id });
      linked = !!row;
    }
  } catch {
    console.error('Could not store the Discord account link.');
  }

  // Qwik implements a redirect by throwing. Keep it outside the error handler.
  throw redirect(
    302,
    linked
      ? '/profile/?success=discord_linked'
      : '/profile/?error=discord_link_failed'
  );
};
