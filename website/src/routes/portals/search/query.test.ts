import { expect } from 'vite-plus/test';
import { userPortals, users } from '../../../util/db';
import { test } from '../../../util/testing/database';
import { queryLimit, searchPortals } from './query';

const gate = {
  portalID: 'Ice_Gate',
  maker: 'a',
  public: 1,
  data: 'private settings',
  img: 'thumbnail',
};

test('literal searches match portal names and usernames across the catalog', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'a', username: 'MyBuilder' });
  await db
    .insert(userPortals)
    .values([gate, { ...gate, portalID: '50% gate', maker: 'absent' }]);
  const find = async (q: string) =>
    (await searchPortals(db, new URLSearchParams({ q })))?.matches;
  const first = [{ id: 1, name: 'Ice_Gate', creator: 'MyBuilder', public: 1 }];
  expect(await find('  iCE_G  ')).toEqual(first);
  expect(await find('BUILD')).toEqual(first);
  expect(await find('_')).toEqual(first);
  expect(await find('%')).toEqual([
    { id: 2, name: '50% gate', creator: null, public: 1 },
  ]);
  expect(await find('settings')).toEqual([]);
  expect(await find('gate')).toHaveLength(2);
});

test('owners see their designs and only admins can request other private matches', async ({
  db,
}) => {
  await db.insert(users).values([{ id: 'b' }, { id: 'admin', rank: 'Admin' }]);
  await db
    .insert(userPortals)
    .values([gate, { ...gate, public: 0 }, { ...gate, maker: '', public: 0 }]);
  const look = async (viewer?: string, showAll = true) =>
    (
      await searchPortals(
        db,
        new URLSearchParams({ q: 'gate', showAll: String(showAll) }),
        viewer
      )
    )?.matches.map((m) => m.id);
  expect(await look()).toEqual([1]);
  expect(await look('b')).toEqual([1]);
  expect(await look('a')).toEqual([2, 1]);
  expect(await look('admin', false)).toEqual([1]);
  expect(await look('admin')).toEqual([3, 2, 1]);
});

test('a new portal between pages does not repeat or shift earlier matches', async ({
  db,
}) => {
  const special = { ...gate, portalID: 'A+B & C' };
  await db
    .insert(userPortals)
    .values(Array.from({ length: 13 }, () => special));
  const params = new URLSearchParams({ q: special.portalID, showAll: 'true' });
  const first = await searchPortals(db, params);
  expect(first?.matches).toHaveLength(12);
  expect(first?.first).toBeNull();
  expect(first?.next).not.toContain('showAll');
  await db.insert(userPortals).values(special);
  const next = new URL(first!.next!, 'https://example.test');
  const last = await searchPortals(db, next.searchParams);
  expect(last?.matches.map((m) => m.id)).toEqual([1]);
  expect(last?.first).toBe('/portals/search/?q=A%2BB+%26+C');
  expect(last?.next).toBeNull();
});

test('empty and oversized searches and invalid page cursors are rejected', async ({
  db,
}) => {
  for (const q of ['', '   ', '\0', 'a'.repeat(queryLimit + 1)]) {
    expect(await searchPortals(db, new URLSearchParams({ q }))).toBeNull();
  }
  for (const before of ['', '0', '-1', '1.2', '4tail', '9007199254740992']) {
    expect(
      await searchPortals(db, new URLSearchParams({ q: 'gate', before }))
    ).toBeNull();
  }
});
