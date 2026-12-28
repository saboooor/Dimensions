import { z } from '@qwik.dev/router';
import { and, eq } from 'drizzle-orm';
import { type AppDatabase, users } from '../../util/db';

export const username = z
  .string()
  .trim()
  .regex(/^[a-zA-Z0-9_]{3,16}$/, 'Use 3–16 letters, numbers or underscores.');
const profile = z.object({
  id: z.string().regex(/^[0-9a-fA-F]{32}$/),
  name: z.string().regex(/^[a-zA-Z0-9_]{3,16}$/),
});
const unavailable = {
  success: false,
  message: 'Could not look up that Minecraft account. Please try again later.',
} as const;

type RequestProfile = (url: string, init: RequestInit) => Promise<Response>;

export async function linkMinecraft(
  db: AppDatabase,
  userId: string,
  name: string,
  expected: string,
  request: RequestProfile = fetch
) {
  let account: z.infer<typeof profile>;
  try {
    const response = await request(
      `https://api.mojang.com/users/profiles/minecraft/${encodeURIComponent(name)}`,
      { signal: AbortSignal.timeout(10000) }
    );
    if (response.status === 204 || response.status === 404) {
      return {
        success: false,
        message: 'Minecraft username not found. Please check spelling.',
      } as const;
    }
    if (!response.ok) return unavailable;
    const result = profile.safeParse(await response.json());
    if (
      !result.success ||
      result.data.name.toLowerCase() !== name.toLowerCase()
    )
      return unavailable;
    account = result.data;
  } catch {
    return unavailable;
  }

  // A different tab may have linked or unlinked an account during the lookup.
  const [changed] = await db
    .update(users)
    .set({ minecraftAccount: account.id.toLowerCase() })
    .where(and(eq(users.id, userId), eq(users.minecraftAccount, expected)))
    .returning({ id: users.id });
  if (!changed)
    return {
      success: false,
      message: 'Your linked account changed. Check your profile and try again.',
    } as const;
  return {
    success: true,
    message: `Successfully linked Minecraft account: ${account.name}`,
    redirectUrl: '/profile?success=minecraft_linked',
  } as const;
}
