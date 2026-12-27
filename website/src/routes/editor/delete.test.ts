import { expect } from 'vite-plus/test';
import { initializeDbIfNeeded, userPortals } from '../../util/db';
import { test } from '../../util/testing/database';
import { onPost } from './index';

test('only a signed-in owner can delete the exact requested record', async ({
  db,
}) => {
  await initializeDbIfNeeded(() => Promise.resolve(db));
  const design = { portalID: 'gate', data: '{}', maker: 'owner', img: '' };
  await db.insert(userPortals).values([design, { ...design, public: 1 }]);
  const remove = async (target: string, viewer?: string) => {
    const url = new URL(`https://example.test/editor/?portal=${target}`);
    const sharedMap = new Map();
    if (viewer) sharedMap.set('session', { user: { id: viewer } });
    const body = new FormData();
    body.set('deletePortal', 'true');
    const request = new Request(url, {
      method: 'POST',
      headers: { Accept: 'application/json' },
      body,
    });
    let status = 0;
    const respond = (code: number) => {
      status = code;
    };
    await onPost({
      url,
      sharedMap,
      request,
      send: respond,
      json: respond,
    } as unknown as Parameters<typeof onPost>[0]);
    return status;
  };
  expect(await remove('1')).toBe(401);
  expect(await remove('1', 'visitor')).toBe(404);
  expect(await remove('2', 'visitor')).toBe(404);
  for (const target of ['1abc', '-1', '0', '1.2', ''])
    expect(await remove(target, 'owner')).toBe(400);
  expect(await db.select().from(userPortals)).toHaveLength(2);
  expect(await remove('1', 'owner')).toBe(200);
  expect(await remove('1', 'owner')).toBe(404);
  expect(await db.select().from(userPortals)).toEqual([
    { id: 2, ...design, public: 1, liked: '[]' },
  ]);
});
