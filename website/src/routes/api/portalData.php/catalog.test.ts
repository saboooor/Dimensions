import { expect } from 'vite-plus/test';
import { users, userPortals } from '../../../util/db';
import { test } from '../../../util/testing/database';
import { listDownloads } from './catalog';

const uuid = 'EDCBA987-6543-4321-ABCD-987654321012';
const portal = {
  portalID: 'gate',
  img: 'unused',
  data: 'configuration',
  maker: 'owner',
};

test('private downloads require a session matching the maker and linked account', async ({
  db,
}) => {
  await db.insert(users).values([
    { id: 'owner', username: 'Alice', minecraftAccount: uuid },
    { id: 'other', username: 'Bob', minecraftAccount: uuid },
  ]);
  await db.insert(userPortals).values([
    { ...portal, public: 1, liked: '[1, "other"]' },
    { ...portal, data: 'private' },
    { ...portal, maker: 'other', data: 'other private' },
  ]);
  const publicDownload = {
    id: 1,
    portalID: 'gate',
    data: 'configuration',
    creator: 'Alice',
    likes: 2,
  };
  expect(await listDownloads(db, uuid)).toEqual([publicDownload]);
  expect(await listDownloads(db, uuid, 'unlinked')).toEqual([publicDownload]);
  expect(await listDownloads(db, '', 'owner')).toEqual([publicDownload]);
  expect(await listDownloads(db, 'wrong', 'owner')).toEqual([publicDownload]);
  const owner = await listDownloads(
    db,
    uuid.toLowerCase().replaceAll('-', ''),
    'owner'
  );
  expect(owner.map((row) => row.data).sort()).toEqual([
    'configuration',
    'private',
  ]);
  const other = await listDownloads(db, uuid, 'other');
  expect(other.map((row) => row.data).sort()).toEqual([
    'configuration',
    'other private',
  ]);
});

test('public configurations survive missing creators and malformed like records', async ({
  db,
}) => {
  await db.insert(userPortals).values([
    { ...portal, public: 1, liked: 'bad' },
    { ...portal, public: 1, liked: 'null' },
    { ...portal, public: 1, liked: '{"value":2}' },
  ]);
  const downloads = await listDownloads(db, '', 'owner');
  expect(downloads).toHaveLength(3);
  for (const row of downloads) {
    expect(row).toMatchObject({
      creator: null,
      likes: 0,
      data: 'configuration',
    });
  }
});
