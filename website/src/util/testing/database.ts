import { drizzle } from 'drizzle-orm/d1';
import { migrate } from 'drizzle-orm/d1/migrator';
import { Miniflare } from 'miniflare';
import { test as base } from 'vite-plus/test';
import * as schema from '../../../drizzle/schema';
import type { AppDatabase } from '../db';

// Each test gets a new local D1 binding with the project's real migrations.
export const test = base.extend<{ db: AppDatabase }>({
  db: async ({ task }, use) => {
    const runtime = new Miniflare({
      modules: true,
      script: 'export default {}',
      d1Databases: { DB: task.id },
    });
    try {
      const db = drizzle(await runtime.getD1Database('DB'), { schema });
      await migrate(db, { migrationsFolder: './drizzle/migrations' });
      await use(db);
    } finally {
      await runtime.dispose();
    }
  },
});
