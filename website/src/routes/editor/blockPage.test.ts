import { expect, test } from 'vite-plus/test';
import registry from '../../lib/blocks.json';
import { blockFilter, blockPage } from './blockPage';

test('paging covers the registry exactly once with at most four rows at a time', () => {
  const pages = blockPage('OBSIDIAN', blockFilter()).pages;
  const blocks = [];
  for (let page = 0; page < pages; page++) {
    const result = blockPage('OBSIDIAN', { query: '', page });
    expect(result.blocks.length).toBeLessThanOrEqual(24);
    expect(result.offset).toBe(blocks.length);
    blocks.push(...result.blocks);
  }
  expect(blocks).toEqual(registry);
});

test('open on the chosen block and prefer material IDs over shared icons', () => {
  for (const block of registry) {
    const result = blockPage(block.id.toUpperCase(), blockFilter());
    expect(result.selected?.key).toBe(block.key);
    expect(result.blocks).toContain(result.selected);
  }
  expect(blockPage('GRASS_BLOCK_SIDE', blockFilter()).selected?.key).toBe(
    'grass_block'
  );
  expect(blockPage('custom:obsidian', blockFilter()).selected).toBeUndefined();
});

test('search the full registry by name, key or ID even from a later page', () => {
  for (const query of [
    ' Nether Portal ',
    'NETHER_PORTAL',
    'minecraft:nether_portal',
  ]) {
    const result = blockPage('obsidian', { query, page: 20 });
    expect(result.page).toBe(0);
    expect(result.blocks.map((block) => block.key)).toEqual(['nether_portal']);
    expect(result.selected?.key).toBe('obsidian');
  }
  expect(
    blockPage('obsidian', { query: 'unknown-rock', page: 0 })
  ).toMatchObject({
    blocks: [],
    total: 0,
    pages: 0,
    page: 0,
    offset: 0,
  });
});
