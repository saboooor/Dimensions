type Data = Record<string, unknown>;

export interface EntityTravel {
  mode: 'default' | 'allow' | 'block';
  mobs: boolean;
}

const entities = 'Options.EnableEntitiesTeleport';
const mobs = 'Options.EnableMobsTeleport';

export function entityTravel(data: Data = {}): EntityTravel | null {
  const allow = data[entities];
  const include = data[mobs];
  for (const value of [allow, include]) {
    if (value !== undefined && value !== 'skip' && typeof value !== 'boolean')
      return null;
  }
  return {
    mode: typeof allow !== 'boolean' ? 'default' : allow ? 'allow' : 'block',
    mobs: include !== false,
  };
}

export function editEntityTravel(data: Data, rule: EntityTravel | null) {
  const before = entityTravel(data);
  if (!rule || !before) return data;
  if (rule.mode === before.mode && rule.mobs === before.mobs) return data;
  const result = { ...data };
  if (rule.mode !== before.mode) {
    // Absence follows the server default, which can change after download.
    if (rule.mode === 'default') delete result[entities];
    else result[entities] = rule.mode === 'allow';
  }
  if (rule.mobs !== before.mobs) result[mobs] = rule.mobs;
  return result;
}
