import { QwikAuth$ } from '@auth/qwik';
import { DrizzleAdapter } from '@auth/drizzle-adapter';
import Discord, { type DiscordProfile } from '@auth/qwik/providers/discord';
import { getDB } from '~/util/db';
import { createMember } from '~/util/createMember';
import { discordAvatar } from '~/util/discordAvatar';

import {
  users,
  accounts,
  sessions,
  verificationTokens,
} from '../../drizzle/schema';
import { eq } from 'drizzle-orm';

// A Worker can only obtain random bytes during a request. Retain one
// fallback per isolate for local runs without a configured AUTH_SECRET.
let temporarySecret: string | undefined;
function fallbackSecret() {
  if (!temporarySecret) {
    console.warn(
      'AUTH_SECRET is missing. Use a stable secret for sign-in across Worker instances.'
    );
    temporarySecret = btoa(
      String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))
    );
  }
  return temporarySecret;
}

export const { onRequest, useSession, useSignIn, useSignOut } = QwikAuth$(
  (event) => {
    const secret =
      event.env.get('AUTH_SECRET') ||
      process.env.AUTH_SECRET ||
      fallbackSecret();
    const db = getDB();

    return {
      providers: [
        Discord({
          profile(profile: DiscordProfile) {
            return {
              id: profile.id,
              name: profile.global_name ?? profile.username,
              username: profile.username,
              email: profile.email,
              image: discordAvatar(profile),
            };
          },
        }),
      ],
      adapter: {
        ...DrizzleAdapter(db, {
          usersTable: users,
          accountsTable: accounts,
          sessionsTable: sessions,
          verificationTokensTable: verificationTokens,
          authenticatorsTable: undefined,
        }),
        createUser: (data) => createMember(db, data),
      },
      trustHost: true,
      secret,
      callbacks: {
        async signIn({ user, account, profile }) {
          if (account?.provider === 'discord' && profile && user.id) {
            const image = discordAvatar(profile);
            if (image && image !== user.image) {
              try {
                await db
                  .update(users)
                  .set({ image })
                  .where(eq(users.id, user.id));
                user.image = image;
              } catch {
                console.error(
                  'Failed to refresh Discord profile picture on sign in.'
                );
              }
            }
          }
          return true;
        },
        session({ session }) {
          const { id, name, email, image } = session.user;

          return {
            expires: session.expires,
            user: {
              id,
              name,
              email,
              image,
            },
          };
        },
      },
    };
  }
);
