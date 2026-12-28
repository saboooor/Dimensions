import { expect } from 'vite-plus/test';
import { test } from '../../util/testing/database';
import { users } from '../../util/db';
import { linkMinecraft, username } from './link';

const player = { id: 'ABCDEF0123456789abcdef0123456789', name: 'Player_One' };

test('only a matching profile links and saves a normalized UUID', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'member' });
  const name = username.parse(' player_one ');
  const linked = await linkMinecraft(db, 'member', name, '', (url, init) => {
    expect(url).toBe(
      'https://api.mojang.com/users/profiles/minecraft/player_one'
    );
    expect(init.signal).toBeInstanceOf(AbortSignal);
    return Promise.resolve(Response.json(player));
  });
  expect(linked.success).toBe(true);
  expect(linked.message).toContain(player.name);
  expect((await db.select().from(users).get())?.minecraftAccount).toBe(
    player.id.toLowerCase()
  );
  for (const invalid of ['aa', 'a.b', 'a/b', 'a'.repeat(17)])
    expect(username.safeParse(invalid).success).toBe(false);
});

test('a failed, malformed or mismatched lookup preserves the link', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'member', minecraftAccount: 'original' });
  for (const request of [
    () => Promise.resolve(new Response(null, { status: 204 })),
    () => Promise.resolve(new Response(null, { status: 404 })),
    () => Promise.resolve(new Response(null, { status: 429 })),
    () => Promise.reject(new Error('offline')),
    () => Promise.resolve(new Response('not JSON')),
    () => Promise.resolve(Response.json({ id: player.id })),
    () => Promise.resolve(Response.json({ ...player, id: 'bad' })),
    () => Promise.resolve(Response.json({ ...player, name: 'Other' })),
  ]) {
    expect(
      (await linkMinecraft(db, 'member', player.name, 'original', request))
        .success
    ).toBe(false);
    expect((await db.select().from(users).get())?.minecraftAccount).toBe(
      'original'
    );
  }
});

test('a pending lookup cannot replace a concurrent link or report success for a removed user', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'member' });
  const changed = await linkMinecraft(
    db,
    'member',
    player.name,
    '',
    async () => {
      await db.update(users).set({ minecraftAccount: 'recent' });
      return Response.json(player);
    }
  );
  expect(changed.success).toBe(false);
  expect((await db.select().from(users).get())?.minecraftAccount).toBe(
    'recent'
  );
  const removed = await linkMinecraft(db, 'missing', player.name, '', () =>
    Promise.resolve(Response.json(player))
  );
  expect(removed.success).toBe(false);
});
