import { expect } from 'vite-plus/test';
import { test } from './testing/database';
import { users } from './db';
import { createMember } from './createMember';

const member = {
  id: 'provider',
  username: 'Builder',
  name: 'Example User',
  image: 'https://example.test/avatar.png',
  email: 'member@example.test',
  emailVerified: null,
};

test('when signups want the same name one keeps it and the other gets a distinct profile', async ({
  db,
}) => {
  const both = await Promise.all([
    createMember(db, member),
    createMember(db, { ...member, email: 'another@example.test' }),
  ]);
  expect(both[0].id).not.toBe(both[1].id);
  expect(both.map((row) => row.username)).toEqual(
    expect.arrayContaining([
      'Builder',
      expect.stringMatching(/^Builder_[0-9a-f]{8}$/),
    ])
  );
  for (const row of both) {
    expect(row.name).toBe(member.name);
    expect(row.image).toBe(member.image);
    expect(row.id).not.toBe(member.id);
    expect(row.points).toBe(0);
  }
});

test('the username fallback cannot override email uniqueness or claim a previous membership', async ({
  db,
}) => {
  const first = await createMember(db, member);
  await expect(
    createMember(db, { ...member, username: 'NewName' })
  ).rejects.toThrow();
  const rows = await db.select().from(users);
  expect(rows).toHaveLength(1);
  expect(rows[0].id).toBe(first.id);
  expect(rows[0].username).toBe('Builder');
});

test('a long or punctuated collision produces a valid editable handle', async ({
  db,
}) => {
  const username = 'example.'.repeat(4);
  await db.insert(users).values({ username });
  const other = await createMember(db, { ...member, username });
  expect(other.username).toMatch(/^[a-zA-Z0-9_]{3,32}$/);
});
