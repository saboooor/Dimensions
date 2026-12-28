import { expect } from 'vite-plus/test';
import { test } from '../../util/testing/database';
import { users } from '../../util/db';
import { canClaimPurchase, claimVerifiedPurchase } from './claim';

test('only one account can link a verified receipt, including case variants', async ({
  db,
}) => {
  await db.insert(users).values([{ id: 'a' }, { id: 'b' }]);
  expect(await canClaimPurchase(db, 'a', 'RECEIPT12345')).toBe(true);
  expect(await canClaimPurchase(db, 'b', 'receipt12345')).toBe(true);
  const claims = await Promise.all([
    claimVerifiedPurchase(db, 'a', 'RECEIPT12345'),
    claimVerifiedPurchase(db, 'b', 'receipt12345'),
  ]);
  expect(claims.filter(Boolean)).toHaveLength(1);
  expect(await canClaimPurchase(db, 'a', 'receipt12345')).toBe(false);
  expect(await canClaimPurchase(db, 'b', 'RECEIPT12345')).toBe(false);
  const entries = await db
    .select({ id: users.id, rank: users.rank, receipt: users.verifiedPaypal })
    .from(users);
  expect(entries.filter((entry) => entry.receipt)).toHaveLength(1);
  expect(entries.filter((entry) => entry.rank === 'Supporter')).toHaveLength(1);
  expect(entries.find((entry) => entry.receipt)?.rank).toBe('Supporter');
});

test('a linked receipt cannot be replaced and no other rank is overwritten', async ({
  db,
}) => {
  const roles = [
    'Owner',
    'Admin',
    'Author',
    'Chad',
    'Premium',
    'Developer',
    'Moderator',
    'Supporter',
  ];
  await db.insert(users).values(roles.map((rank) => ({ id: rank, rank })));
  for (const role of roles) {
    expect(await claimVerifiedPurchase(db, role, role + '-receipt')).toBe(true);
    expect(await claimVerifiedPurchase(db, role, role + '-another')).toBe(
      false
    );
  }
  const entries = await db
    .select({ id: users.id, rank: users.rank, receipt: users.verifiedPaypal })
    .from(users);
  for (const item of entries) {
    expect(item.rank).toBe(item.id);
    expect(item.receipt).toBe(item.id + '-receipt');
  }
  expect(await claimVerifiedPurchase(db, 'absent', 'nonexistent')).toBe(false);
});

test('two completed checkouts for one account can claim just one receipt', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'member', rank: 'Member' });
  const result = await Promise.all(
    ['FIRST', 'SECOND'].map((id) => claimVerifiedPurchase(db, 'member', id))
  );
  expect(result.filter(Boolean)).toHaveLength(1);
  const [row] = await db.select().from(users);
  expect(row.rank).toBe('Supporter');
  expect(row.verifiedPaypal).toBe(result[0] ? 'FIRST' : 'SECOND');
});
