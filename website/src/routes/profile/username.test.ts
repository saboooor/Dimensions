import { expect } from 'vite-plus/test';
import { users } from '../../util/db';
import { test } from '../../util/testing/database';
import { changeUsername } from './username';

test('one rename wins and a retry preserves the chosen username', async ({
  db,
}) => {
  await db.insert(users).values([
    { id: 'a', username: 'Alice' },
    { id: 'b', username: 'Ben' },
  ]);
  const results = await Promise.all(
    ['a', 'b'].map((id) => changeUsername(db, id, 'Builder'))
  );
  expect(results.filter(Boolean)).toHaveLength(1);
  const winner = results[0] ? 'a' : 'b';
  expect(await changeUsername(db, winner, 'Builder')).toBe(true);
  expect(await changeUsername(db, 'removed', 'Available')).toBe(false);
  const rows = await db
    .select({ name: users.username })
    .from(users)
    .orderBy(users.id);
  expect(rows.map((row) => row.name)).toEqual(
    results[0] ? ['Builder', 'Ben'] : ['Alice', 'Builder']
  );
});
