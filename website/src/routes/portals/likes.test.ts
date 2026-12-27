import { expect } from 'vite-plus/test';
import { userPortals } from '../../util/db';
import { test } from '../../util/testing/database';
import { togglePortalLike } from './likes';

const portal = { maker: 'a', portalID: 'Gate', data: '', img: '', public: 1 };

test('concurrent likes preserve other users and allow individual removal', async ({
  db,
}) => {
  await db.insert(userPortals).values({ ...portal, liked: '[123]' });
  await Promise.all(
    ['a', 'b', 'c'].map((id) => togglePortalLike(db, 1, id, false))
  );
  expect(await togglePortalLike(db, 1, '123', false)).toEqual({
    isLiked: false,
    likesCount: 3,
  });
  const [row] = await db.select().from(userPortals);
  expect(JSON.parse(row.liked)).toEqual(
    expect.arrayContaining(['a', 'b', 'c'])
  );
  expect(await togglePortalLike(db, 1, 'b', false)).toEqual({
    isLiked: false,
    likesCount: 2,
  });
});

test('private portal likes are limited to the owner and admins', async ({
  db,
}) => {
  await db.insert(userPortals).values({ ...portal, public: 0 });
  expect(await togglePortalLike(db, 1, 'b', false)).toBeNull();
  expect(await togglePortalLike(db, 1, 'a', false)).toEqual({
    isLiked: true,
    likesCount: 1,
  });
  expect(await togglePortalLike(db, 1, 'b', true)).toEqual({
    isLiked: true,
    likesCount: 2,
  });
  expect(await togglePortalLike(db, 99, 'a', false)).toBeNull();
});

test('legacy non-array values are treated as empty', async ({ db }) => {
  for (const liked of ['broken', '{}', 'null']) {
    const [row] = await db
      .insert(userPortals)
      .values({ ...portal, liked })
      .returning();
    expect(await togglePortalLike(db, row.id, 'a', false)).toEqual({
      isLiked: true,
      likesCount: 1,
    });
  }
});
