import registry from '../../lib/blocks.json';

const pageSize = 24;
const indexed = registry.map((block) => ({
  block,
  search: (block.name + '\n' + block.id).toLowerCase(),
}));
const byKey = new Map(registry.map((block) => [block.key, block]));
const byIcon = new Map(registry.map((block) => [block.icon, block]));

export function blockFilter() {
  return { query: '', page: null as number | null };
}

export function blockPage(
  value: string,
  filter: ReturnType<typeof blockFilter>
) {
  // A material can share its texture with another block, e.g. bamboo and bamboo_block.
  const key = value
    .trim()
    .toLowerCase()
    .replace(/^minecraft:/, '');
  const selected = byKey.get(key) ?? byIcon.get(key);
  const query = filter.query.trim().toLowerCase();
  const matches = query
    ? indexed.filter(({ search }) => search.includes(query))
    : indexed;
  const initial = !query && selected ? registry.indexOf(selected) : 0;
  const pages = Math.ceil(matches.length / pageSize);
  const page = Math.max(
    0,
    Math.min(filter.page ?? Math.floor(initial / pageSize), pages - 1)
  );
  const offset = page * pageSize;
  const blocks = matches
    .slice(offset, offset + pageSize)
    .map(({ block }) => block);
  return { selected, blocks, page, pages, offset, total: matches.length };
}
