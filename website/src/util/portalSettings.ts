type Section = Record<string, unknown>;

function isSection(value: unknown): value is Section {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** Expand dotted portal settings from the editor's save format into YAML sections. */
export function expandPortalSettings(state: Section): Section {
  const result: Section = {};
  for (const [key, value] of Object.entries(state)) {
    if (value === 'skip' || value === undefined) continue;
    const path = key.split('.');
    // Saved settings can originate from other users. Never traverse inherited objects.
    if (
      path.some(
        (part) =>
          part === '__proto__' || part === 'constructor' || part === 'prototype'
      )
    )
      continue;

    let section = result;
    for (const part of path.slice(0, -1)) {
      const existing = Object.hasOwn(section, part) ? section[part] : undefined;
      const child = isSection(existing) ? existing : {};
      section[part] = child;
      section = child;
    }
    section[path[path.length - 1]] = isSection(value)
      ? structuredClone(value)
      : value;
  }
  return result;
}
