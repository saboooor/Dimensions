import { expect } from 'vite-plus/test';
import { eq } from 'drizzle-orm';
import { users } from '../../util/db';
import { test } from '../../util/testing/database';
import { unlinkMinecraft } from './unlink';

test('only a signed-in user can confirm their currently linked account', async ({
  db,
}) => {
  await db.insert(users).values([
    { id: 'first', minecraftAccount: 'account-a' },
    { id: 'other', minecraftAccount: 'account-b' },
  ]);
  expect(await unlinkMinecraft(db, undefined, 'account-a')).toBe(false);
  expect(await unlinkMinecraft(db, 'other', 'account-a')).toBe(false);
  expect(await unlinkMinecraft(db, 'first', '')).toBe(false);
  expect(await unlinkMinecraft(db, 'first', 'account-a')).toBe(true);
  expect(await unlinkMinecraft(db, 'first', 'account-a')).toBe(false);
  const links = await db
    .select({ id: users.id, uuid: users.minecraftAccount })
    .from(users)
    .orderBy(users.id);
  expect(links).toEqual([
    { id: 'first', uuid: '' },
    { id: 'other', uuid: 'account-b' },
  ]);
});

test('a stale confirmation leaves a newly linked account intact', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'user', minecraftAccount: 'original' });
  await db
    .update(users)
    .set({ minecraftAccount: 'new' })
    .where(eq(users.id, 'user'));
  expect(await unlinkMinecraft(db, 'user', 'original')).toBe(false);
  expect(
    await db.select({ uuid: users.minecraftAccount }).from(users).get()
  ).toEqual({ uuid: 'new' });
});
