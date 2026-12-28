import { test as base } from 'vite-plus/test';
import type { AppDatabase } from '../db';
import { withLocalD1 } from './localD1';

export const test = base.extend<{ db: AppDatabase }>({
  db: async ({ task }, use) => {
    await withLocalD1(task.id, (db) => use(db));
  },
});
