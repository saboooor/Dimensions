import { expect } from 'vite-plus/test';
import { eq, sql } from 'drizzle-orm';
import { cosmetics, minecraftUuid, users, type AppDatabase } from './db';
import { test } from './testing/database';
import {
  choicesFor,
  preferencesForPlayer,
  readPreferences,
  savePreferences,
} from './cosmetics';

const viewer = {
  id: 'u',
  username: 'Alex',
  minecraftAccount: 'abc',
  rank: 'member',
};
const selected = {
  postIgnitePortal: 'FLAME',
  postDestroyPortal: 'NOTHING',
  postUsePortal: 'NOTHING',
  onPortalTick: 'SNOW',
};

async function catalog(db: AppDatabase) {
  await db.insert(users).values(viewer);
  await db.insert(cosmetics).values([
    { name: 'FLAME', used: '["ignite"]', access: '["member"]' },
    { name: 'SNOW', used: '["tick"]', access: '["Alex"]' },
    { name: 'PRIVATE', used: '["ignite"]', access: '["admin"]' },
    { name: 'BAD_EVENTS', used: '{', access: '["member"]' },
    { name: 'BAD_ACCESS', used: '["tick"]', access: '"member"' },
  ]);
}

test('choices use exact name or rank grants and exclude malformed catalog entries', async ({
  db,
}) => {
  await catalog(db);
  const choices = await choicesFor(db, viewer);
  expect(choices).toEqual([
    { name: 'FLAME', used: ['ignite'] },
    { name: 'SNOW', used: ['tick'] },
  ]);
  expect(await choicesFor(db, { ...viewer, rank: '', username: null })).toEqual(
    []
  );
  expect(await choicesFor(db, { ...viewer, minecraftAccount: '' })).toEqual([]);
});

test('invalid, wrong-event and unavailable choices leave the saved preferences intact', async ({
  db,
}) => {
  await catalog(db);
  expect(await savePreferences(db, 'u', selected)).toBe(true);
  for (const name of ['SNOW', 'PRIVATE', 'missing', 'BAD_EVENTS', '']) {
    expect(
      await savePreferences(db, 'u', { ...selected, postIgnitePortal: name })
    ).toBe(false);
  }
  await db.update(users).set({ minecraftAccount: '' }).where(eq(users.id, 'u'));
  expect(await savePreferences(db, 'u', readPreferences([]))).toBe(false);
  const saved = await db
    .select({ raw: users.ingameCosmetics })
    .from(users)
    .get();
  expect(JSON.parse(saved!.raw)).toEqual(selected);
});

test('stored preferences recover per slot when input is malformed or access changes', async ({
  db,
}) => {
  await catalog(db);
  const choices = await choicesFor(db, viewer);
  for (const raw of ['null', '[]', '{}', 'not JSON']) {
    expect(readPreferences(choices, raw)).toEqual(readPreferences([]));
  }
  const stale = JSON.stringify({
    ...selected,
    postUsePortal: 'SNOW',
    extra: 'private',
  });
  expect(readPreferences(choices, stale)).toEqual(selected);
  const renamed = await choicesFor(db, { ...viewer, username: 'Different' });
  expect(readPreferences(renamed, stale)).toEqual({
    ...selected,
    onPortalTick: 'NOTHING',
  });
  expect(await savePreferences(db, 'u', readPreferences([]))).toBe(true);
});

test('the cosmetics lookup uses the same index for dashed and compact UUIDs', async ({
  db,
}) => {
  await catalog(db);
  const dashed = '01234567-89AB-CDEF-0123-456789ABCDEF';
  const compact = dashed.replaceAll('-', '').toLowerCase();
  for (const stored of [dashed, compact]) {
    await db
      .update(users)
      .set({
        minecraftAccount: stored,
        ingameCosmetics: JSON.stringify(selected),
      })
      .where(eq(users.id, viewer.id));
    for (const input of [dashed, compact]) {
      expect(await preferencesForPlayer(db, input)).toEqual(selected);
    }
  }
  expect(await preferencesForPlayer(db, '---')).toEqual(readPreferences([]));
  expect(await preferencesForPlayer(db, 'unknown')).toEqual(
    readPreferences([])
  );

  const plan = await db.all<{ detail: string }>(sql`explain query plan
    select id from ${users} where ${minecraftUuid(users.minecraftAccount)} = ${compact}`);
  expect(plan.some((row) => row.detail.includes('user_minecraft_uuid'))).toBe(
    true
  );
});
