import { expect } from 'vite-plus/test';
import { users, userPortals } from '../../../util/db';
import { test } from '../../../util/testing/database';
import { listDownloads, listSummaries } from './catalog';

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

test('summaries keep dotted and nested icons without returning configuration data', async ({
  db,
}) => {
  const fields = [
    { 'Portal.Frame.Material': 'STONE' },
    {
      Portal: { Frame: { Material: 'GOLD_BLOCK' } },
      'Portal.Frame.Material': 'IRON_BLOCK',
    },
    { Portal: { Frame: { Material: 'DIAMOND_BLOCK' } } },
    { 'Portal.Frame': { Material: 'OBSIDIAN' } },
    { Enable: false },
  ];
  const data = [
    ...fields.map((entry) =>
      JSON.stringify({
        data: entry,
        particleLayers: [{ label: 'private draft' }],
      })
    ),
    'broken',
    'null',
    '{}',
    '{"data":[]}',
    '{"data":{}}',
    '{"data":{"skip":"skip"}}',
    '{"data":{"Addon.constructor.value":"bad"}}',
  ];
  await db
    .insert(userPortals)
    .values(data.map((data) => ({ ...portal, public: 1, data })));
  const icons = await listSummaries(db, '');
  expect(icons.map((row) => row.block)).toEqual([
    'STONE',
    'IRON_BLOCK',
    'DIAMOND_BLOCK',
    'OBSIDIAN',
    null,
  ]);
  for (const icon of icons) expect(icon).not.toHaveProperty('data');
});

test('selecting a download rechecks visibility with the same owner rules as browsing', async ({
  db,
}) => {
  await db
    .insert(users)
    .values({ id: 'owner', username: 'Alice', minecraftAccount: uuid });
  const data = JSON.stringify({ data: { Enable: false } });
  await db.insert(userPortals).values([
    { ...portal, public: 1, data },
    { ...portal, data },
  ]);
  expect((await listSummaries(db, uuid)).map((row) => row.id)).toEqual([1]);
  expect((await listSummaries(db, uuid, 'owner')).map((row) => row.id)).toEqual(
    [1, 2]
  );
  expect(await listDownloads(db, uuid, undefined, 1)).toMatchObject([
    { id: 1, data },
  ]);
  expect(await listDownloads(db, uuid, undefined, 2)).toEqual([]);
  expect(await listDownloads(db, uuid, 'other', 2)).toEqual([]);
  expect(await listDownloads(db, 'wrong', 'owner', 2)).toEqual([]);
  expect(await listDownloads(db, uuid, 'owner', 2)).toMatchObject([
    { id: 2, data },
  ]);
  expect(await listDownloads(db, uuid, 'owner', 3)).toEqual([]);
});
