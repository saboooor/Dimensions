import type { RequestEventCommon } from '@qwik.dev/router';
import { eq } from 'drizzle-orm';
import { expect } from 'vite-plus/test';
import { getSessionAdmin } from './auth';
import { initializeDbIfNeeded, users } from './db';
import { test } from './testing/database';

function request(id?: string) {
  const sharedMap = new Map();
  if (id) sharedMap.set('session', { user: { id } });
  return { sharedMap } as unknown as RequestEventCommon;
}

test('admin actions recheck the role even after the page was loaded', async ({
  db,
}) => {
  await initializeDbIfNeeded(() => Promise.resolve(db));
  await db.insert(users).values([
    { id: 'a', rank: 'Admin' },
    { id: 'b', rank: 'owner' },
  ]);
  const admin = request('a');
  expect((await getSessionAdmin(admin))?.id).toBe('a');
  expect((await getSessionAdmin(request('b')))?.id).toBe('b');

  await db.update(users).set({ rank: 'member' }).where(eq(users.id, 'a'));
  for (const event of [admin, request(), request('missing')]) {
    expect(await getSessionAdmin(event)).toBeNull();
  }
});
