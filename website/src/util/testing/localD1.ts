import { drizzle } from 'drizzle-orm/d1';
import { migrate } from 'drizzle-orm/d1/migrator';
import { Miniflare } from 'miniflare';
import * as schema from '../../../drizzle/schema';
import type { AppDatabase } from '../db';

type Binding = Env['dimensions'];

// Each test and the production Worker smoke check get a fresh, migrated local database.
export async function withLocalD1(
  name: string,
  use: (db: AppDatabase, binding: Binding) => Promise<void>
) {
  const runtime = new Miniflare({
    modules: true,
    script: 'export default {}',
    d1Databases: { DB: name },
  });
  try {
    const binding = (await runtime.getD1Database('DB')) as Binding;
    const db = drizzle(binding, { schema });
    await migrate(db, { migrationsFolder: './drizzle/migrations' });
    await use(db, binding);
  } finally {
    await runtime.dispose();
  }
}
