import { dump, YAML11_SCHEMA } from 'js-yaml';

type Section = Record<string, unknown>;

export function isSection(value: unknown): value is Section {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

// Qwik state can include reactive proxies that structuredClone cannot read.
function copySetting(value: unknown): unknown {
  if (Array.isArray(value)) return value.map(copySetting);
  if (!isSection(value)) return value;
  return Object.fromEntries(
    Object.entries(value).map(([key, item]) => [key, copySetting(item)])
  );
}

/** Expand dotted portal settings from the editor's save format into YAML sections. */
export function expandPortalSettings(state: Section): Section {
  const result: Section = {};
  const entries = Object.entries(state).map(([key, value]) => ({
    path: key.split('.'),
    value,
  }));
  // Apply explicit edits after any enclosing sections, regardless of key order.
  if (entries.some(({ value }) => isSection(value)))
    entries.sort((a, b) => a.path.length - b.path.length);
  for (const { path, value } of entries) {
    if (value === 'skip' || value === undefined) continue;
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
    section[path[path.length - 1]] = copySetting(value);
  }
  return result;
}

// Bukkit interprets unquoted scalars such as "on" using YAML 1.1 rules.
export function dumpBukkitYaml(config: unknown) {
  return dump(config, { schema: YAML11_SCHEMA, noRefs: true });
}

// Legacy portal files may exceed the editor's current form limits. Only validate
// the saved settings envelope here, independently of the interactive controls.
export function preparePortalDownload(raw: string) {
  try {
    const saved: unknown = JSON.parse(raw);
    if (!isSection(saved) || !isSection(saved.data)) return null;
    const nested = expandPortalSettings(saved.data);
    if (!Object.keys(nested).length) return null;
    const frame = isSection(nested.Portal) ? nested.Portal.Frame : undefined;
    const material = isSection(frame) ? frame.Material : undefined;
    return {
      block:
        typeof material === 'string' && material.trim() ? material : 'STONE',
      yml: dumpBukkitYaml(nested),
    };
  } catch {
    // A damaged entry must not interrupt the rest of the catalog.
    return null;
  }
}
