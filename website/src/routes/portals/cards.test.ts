import { expect } from 'vite-plus/test';
import { eq } from 'drizzle-orm';
import { userPortals, users } from '../../util/db';
import { test } from '../../util/testing/database';
import { listPortalCards, parsePage } from './cards';

const portal = {
  maker: 'creator',
  portalID: 'Gate',
  data: 'large configuration',
  img: 'image',
  public: 1,
};

test('cards project creator and likes without loading private data', async ({
  db,
}) => {
  await db.insert(users).values({
    id: 'creator',
    username: 'Builder',
    email: 'private@example.org',
  });
  await db.insert(userPortals).values({ ...portal, liked: '[123,"bob"]' });
  for (const viewer of ['123', 'bob', 'other', undefined]) {
    const result = await listPortalCards(db, 1, viewer);
    expect(result).toEqual({
      portals: [
        {
          id: 1,
          maker: 'creator',
          portalID: 'Gate',
          img: 'image',
          public: 1,
          creator: 'Builder',
          likesCount: 2,
          isLiked: viewer === '123' || viewer === 'bob',
        },
      ],
      hasMore: false,
    });
  }
});

test('only owners and authorized admins see private portals', async ({
  db,
}) => {
  await db
    .insert(userPortals)
    .values([
      portal,
      { ...portal, public: 0 },
      { ...portal, maker: '', public: 0 },
    ]);
  expect((await listPortalCards(db, 1)).portals).toHaveLength(1);
  expect((await listPortalCards(db, 1, 'other')).portals).toHaveLength(1);
  expect((await listPortalCards(db, 1, 'creator')).portals).toHaveLength(2);
  expect((await listPortalCards(db, 1, 'admin', true)).portals).toHaveLength(3);
});

test('page boundaries use a lookahead without skipping or repeating cards', async ({
  db,
}) => {
  await db.insert(userPortals).values(Array.from({ length: 8 }, () => portal));
  expect((await listPortalCards(db, 1)).hasMore).toBe(false);
  await db.insert(userPortals).values(portal);
  const first = await listPortalCards(db, 1);
  const last = await listPortalCards(db, 2);
  expect(first.hasMore).toBe(true);
  expect(first.portals.map((card) => card.id)).toEqual([
    9, 8, 7, 6, 5, 4, 3, 2,
  ]);
  expect(last.hasMore).toBe(false);
  expect(last.portals.map((card) => card.id)).toEqual([1]);
  expect(await listPortalCards(db, 3)).toEqual({ portals: [], hasMore: false });
});

test('missing creators and malformed likes do not hide other cards', async ({
  db,
}) => {
  await db.insert(userPortals).values(
    ['bad', '{"a":"viewer"}', 'null', '"viewer"'].map((liked) => ({
      ...portal,
      liked,
    }))
  );
  const { portals } = await listPortalCards(db, 1, 'viewer');
  expect(portals).toHaveLength(4);
  for (const card of portals) {
    expect(card).toMatchObject({
      creator: 'Unknown',
      likesCount: 0,
      isLiked: false,
    });
  }
});

test('invalid page numbers cannot produce negative or unsafe offsets', () => {
  expect(parsePage(null)).toBe(1);
  expect(parsePage('12')).toBe(12);
  for (const value of ['', '0', '-1', '3.5', '1a', '1e2', '9007199254740991']) {
    expect(parsePage(value)).toBeNull();
  }
});

test('an older page starts at the last seen ID even if newer rows change', async ({
  db,
}) => {
  await db.insert(userPortals).values(Array.from({ length: 12 }, () => portal));
  const first = await listPortalCards(db, 1);
  const next = parsePage(null, String(first.portals.at(-1)!.id))!;
  await db.insert(userPortals).values(portal);
  const older = async () =>
    (await listPortalCards(db, next)).portals.map((p) => p.id);
  expect(await older()).toEqual([4, 3, 2, 1]);
  await db.delete(userPortals).where(eq(userPortals.id, 12));
  await db.delete(userPortals).where(eq(userPortals.id, 5));
  expect(await older()).toEqual([4, 3, 2, 1]);
});

test('cursor pages keep visibility rules and count only accessible results', async ({
  db,
}) => {
  await db
    .insert(userPortals)
    .values([
      portal,
      { ...portal, public: 0 },
      ...Array.from({ length: 7 }, () => portal),
      portal,
    ]);
  const next = parsePage(null, '10')!;
  const guest = await listPortalCards(db, next);
  expect(guest.portals.map((p) => p.id)).toEqual([9, 8, 7, 6, 5, 4, 3, 1]);
  expect(guest.hasMore).toBe(false);
  for (const page of [
    await listPortalCards(db, next, 'creator'),
    await listPortalCards(db, next, 'admin', true),
  ]) {
    expect(page.portals.map((p) => p.id)).toEqual([9, 8, 7, 6, 5, 4, 3, 2]);
    expect(page.hasMore).toBe(true);
  }
});

test('rejects malformed cursors and requests with both page and cursor', () => {
  expect(parsePage(null, '23')).toEqual({ before: 23 });
  expect(parsePage('1', '23')).toBeNull();
  for (const before of [
    '',
    '0',
    '-1',
    '1.5',
    '03',
    '4a',
    '1e2',
    '9007199254740992',
  ]) {
    expect(parsePage(null, before)).toBeNull();
  }
});
