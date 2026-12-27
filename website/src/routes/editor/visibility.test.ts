import { expect } from 'vite-plus/test';
import { userPortals } from '../../util/db';
import { test } from '../../util/testing/database';
import { changeVisibility } from './visibility';

const saved = {
  maker: 'author',
  portalID: 'Sky',
  data: 'saved settings',
  img: 'thumbnail',
  liked: '["viewer"]',
};

test('publish, retry and unpublish only change visibility', async ({ db }) => {
  await db.insert(userPortals).values(saved);
  expect(await changeVisibility(db, 'author', 1, '1')).toBe(1);
  expect(await changeVisibility(db, 'author', 1, '1')).toBe(1);
  const [published] = await db.select().from(userPortals);
  expect(published).toEqual({ id: 1, ...saved, public: 1 });
  expect(await changeVisibility(db, 'author', 1, '0')).toBe(0);
  expect(await changeVisibility(db, 'author', 1, '0')).toBe(0);
});

test('unrelated accounts and invalid targets cannot publish a design', async ({
  db,
}) => {
  await db.insert(userPortals).values(saved);
  expect(await changeVisibility(db, 'visitor', 1, '1')).toBeNull();
  expect(await changeVisibility(db, 'author', 2, '1')).toBeNull();
  expect(await changeVisibility(db, 'author', 1, '2')).toBeNull();
  expect(await db.select().from(userPortals)).toEqual([
    { id: 1, ...saved, public: 0 },
  ]);
});

test('legacy toggle requests still switch the current value atomically', async ({
  db,
}) => {
  await db.insert(userPortals).values(saved);
  expect(await changeVisibility(db, 'author', 1, null)).toBe(1);
  expect(await changeVisibility(db, 'author', 1, null)).toBe(0);
});
