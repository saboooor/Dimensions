import { and, eq, isNull } from 'drizzle-orm';
import { type AppDatabase, cosmetics, minecraftUuid, users } from './db';

const events = {
  postIgnitePortal: 'ignite',
  postDestroyPortal: 'destroy',
  postUsePortal: 'use',
  onPortalTick: 'tick',
} as const;

type EventKey = keyof typeof events;
export type Preferences = Record<EventKey, string>;
export type Choice = { name: string; used: string[] };
type Viewer = Pick<
  typeof users.$inferSelect,
  'rank' | 'username' | 'minecraftAccount'
>;

function strings(raw: string): string[] {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (Array.isArray(parsed))
      return parsed.filter(
        (item): item is string => typeof item === 'string' && !!item
      );
  } catch {
    // A bad row should not hide the rest of the catalog.
  }
  return [];
}

export async function preferencesForPlayer(db: AppDatabase, rawUuid: string) {
  const uuid = rawUuid.replaceAll('-', '').toLowerCase();
  if (!uuid) return readPreferences([]);

  const user = await db
    .select({
      rank: users.rank,
      username: users.username,
      minecraftAccount: users.minecraftAccount,
      ingameCosmetics: users.ingameCosmetics,
    })
    .from(users)
    .where(eq(minecraftUuid(users.minecraftAccount), uuid))
    .get();

  const choices = user ? await choicesFor(db, user) : [];
  return readPreferences(choices, user?.ingameCosmetics);
}

export async function choicesFor(
  db: AppDatabase,
  viewer: Viewer
): Promise<Choice[]> {
  if (!viewer.minecraftAccount) return [];
  const catalog = await db
    .select({
      name: cosmetics.name,
      used: cosmetics.used,
      access: cosmetics.access,
    })
    .from(cosmetics);
  return catalog.flatMap(({ name, used, access }) => {
    const allowed = strings(access);
    if (
      !allowed.includes(viewer.rank) &&
      !(viewer.username && allowed.includes(viewer.username))
    )
      return [];
    const slots = strings(used);
    return slots.length ? [{ name, used: slots }] : [];
  });
}

function canUse(choices: Choice[], key: EventKey, name: unknown) {
  return (
    name === 'NOTHING' ||
    choices.some(
      (item) => item.name === name && item.used.includes(events[key])
    )
  );
}

export function readPreferences(choices: Choice[], raw?: string): Preferences {
  let saved: Partial<Preferences> | null = null;
  try {
    const parsed: unknown = raw ? JSON.parse(raw) : null;
    if (parsed && typeof parsed === 'object') saved = parsed;
  } catch {
    // Fall back to empty slots for malformed preferences.
  }
  const result: Preferences = {
    postIgnitePortal: 'NOTHING',
    postDestroyPortal: 'NOTHING',
    postUsePortal: 'NOTHING',
    onPortalTick: 'NOTHING',
  };
  for (const key of Object.keys(events) as EventKey[]) {
    const name = saved?.[key];
    if (name && canUse(choices, key, name)) result[key] = name;
  }
  return result;
}

export async function savePreferences(
  db: AppDatabase,
  userId: string,
  values: Preferences
) {
  const viewer = await db
    .select({
      rank: users.rank,
      username: users.username,
      minecraftAccount: users.minecraftAccount,
    })
    .from(users)
    .where(eq(users.id, userId))
    .get();
  if (!viewer?.minecraftAccount) return false;
  const choices = await choicesFor(db, viewer);
  if (
    !(Object.keys(events) as EventKey[]).every((key) =>
      canUse(choices, key, values[key])
    )
  )
    return false;

  // Do not apply a selection after a concurrent unlink, rename or rank change.
  const [updated] = await db
    .update(users)
    .set({ ingameCosmetics: JSON.stringify(values) })
    .where(
      and(
        eq(users.id, userId),
        eq(users.minecraftAccount, viewer.minecraftAccount),
        eq(users.rank, viewer.rank),
        viewer.username === null
          ? isNull(users.username)
          : eq(users.username, viewer.username)
      )
    )
    .returning({ id: users.id });
  return !!updated;
}
