// A malformed or multiline entry cannot round trip through one name per line.
// Keep the original setting intact instead of treating it as unrestricted.
export function sourceWorldsText(value: unknown): string | null {
  if (value === undefined || value === 'skip') return '';
  if (
    !Array.isArray(value) ||
    !value.every(
      (entry) =>
        typeof entry === 'string' &&
        entry &&
        entry.trim() === entry &&
        !/[\r\n]/.test(entry)
    )
  )
    return null;
  return value.join('\n');
}

export function sourceWorlds(text: string) {
  return text
    .split(/\r\n?|\n/)
    .map((line) => line.trim())
    .filter(Boolean);
}

export function sourceWorldsHint(text: string) {
  const rules = new Set(sourceWorlds(text));
  if (!rules.size) return 'All source worlds are allowed.';
  if (rules.has('all')) {
    return [...rules].some((rule) => rule.startsWith('!'))
      ? 'All source worlds except the exclusions are allowed.'
      : 'All source worlds are allowed.';
  }
  for (const name of rules) {
    if (!name.startsWith('!') && !rules.has('!' + name))
      return 'Only listed worlds are allowed. Exclusions take priority.';
  }
  return null;
}
