import { expect, test } from 'vite-plus/test';
import { buildProject, initialDesign } from './project';
import { sourceWorlds, sourceWorldsHint } from './sourceWorlds';

test('one world per line retains names, spaces and exact exclusion rules', () => {
  expect(sourceWorlds('  all\r\n\r\n!My World\n!End \n')).toEqual([
    'all',
    '!My World',
    '!End',
  ]);
  expect(sourceWorldsHint('  ')).toMatch(/All source/);
  expect(sourceWorldsHint('all\n!End')).toMatch(/except/);
  expect(sourceWorldsHint('end\n!End')).toMatch(/Only listed/);
  expect(sourceWorldsHint('End\n!End')).toBeNull();
  expect(sourceWorldsHint('!End')).toBeNull();
});

test('unrepresentable world lists remain unchanged on unrelated edits', () => {
  for (const rules of ['one world', [false], ['a\nb'], [''], [' world ']]) {
    const saved = { data: { 'Options.AllowedWorlds': rules }, addons: [] };
    const store = {
      ...initialDesign(saved, 'portal'),
      particleFreq: 20,
      addons: [],
      particleLayers: [],
    };
    expect(store.allowedWorlds).toBeNull();
    store.width = 8;
    expect(buildProject(store, saved).data['Options.AllowedWorlds']).toEqual(
      rules
    );
  }
});
