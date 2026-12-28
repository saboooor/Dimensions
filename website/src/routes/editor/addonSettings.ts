import { isSection } from '../../util/portalSettings';

type Data = Record<string, unknown>;

// Portal YAML nests these fields. Older saved designs also use Addon.Name
// sections and Addon.Name.Field keys. Keep each untouched setting in place.
function group(data: Data, name: string) {
  if (data.Addon !== undefined && !isSection(data.Addon)) return null;
  const root: Data = data.Addon ?? {};
  const section = 'Addon.' + name;
  const flat = Object.hasOwn(data, section);
  const values = flat ? data[section] : root[name];
  if (values !== undefined && !isSection(values)) return null;
  if (flat && Object.hasOwn(root, name)) return null;
  const fields: Data = values ?? {};

  function read(key: string): unknown {
    const path = section + '.' + key;
    const local = name + '.' + key;
    if (Object.hasOwn(data, path) && data[path] !== 'skip') return data[path];
    if (Object.hasOwn(root, local)) return root[local];
    return fields[key];
  }

  function update(changes: Data): Data {
    if (!Object.keys(changes).length) return data;
    const updated = { ...data };
    const addon = { ...root };
    // Store edited leaves inside a section, so even literal text such as
    // "skip" survives the legacy top-level placeholder used by the exporter.
    const edited = { ...fields };
    for (const [key, value] of Object.entries(changes)) {
      if (value === undefined) delete edited[key];
      else edited[key] = value;
      delete updated[section + '.' + key];
      delete addon[name + '.' + key];
    }
    if (flat) updated[section] = edited;
    else addon[name] = edited;
    if (!flat || data.Addon !== undefined) updated.Addon = addon;
    return updated;
  }
  return { read, update };
}

type Group = NonNullable<ReturnType<typeof group>>;

function permissionName(node: string) {
  const name = node.trim();
  return name.toLowerCase() === 'none' ? '' : name;
}

function parsePermission(permission: Group) {
  const node = permission.read('Node');
  const message = permission.read('DenyMessage');
  if (
    (node !== undefined &&
      (typeof node !== 'string' || !node.trim() || /[\r\n]/.test(node))) ||
    (message !== undefined && typeof message !== 'string')
  )
    return null;
  return {
    node: permissionName(node ?? ''),
    denyMessage: message ?? 'You have no permission to use this portal.',
  };
}

function permissionSettings(data: Data) {
  const permission = group(data, 'Permission');
  return permission && parsePermission(permission);
}

export type PermissionSettings = ReturnType<typeof permissionSettings>;

function editPermission(data: Data, current: PermissionSettings) {
  const permission = group(data, 'Permission');
  if (!permission || !current) return data;
  const before = parsePermission(permission);
  if (!before) return data;
  const changes: Data = {};
  const name = permissionName(current.node);
  if (name !== before.node) changes.Node = name || 'none';
  if (current.denyMessage !== before.denyMessage)
    changes.DenyMessage = current.denyMessage;
  return permission.update(changes);
}

function normalizeMessage(message: string) {
  return !message.trim() || message.trim().toLowerCase() === 'none'
    ? ''
    : message;
}

function messageOnUse(data: Data) {
  if (data.Addon !== undefined && !isSection(data.Addon)) return null;
  const flat = data['Addon.MessageOnUse'];
  const value =
    flat === undefined || flat === 'skip' ? data.Addon?.MessageOnUse : flat;
  if (value === undefined) return '';
  return typeof value === 'string' ? normalizeMessage(value) : null;
}

function editMessage(data: Data, message: string | null) {
  const before = messageOnUse(data);
  if (before === null || message === null) return data;
  const after = normalizeMessage(message);
  if (after === before) return data;
  const updated = { ...data };
  delete updated['Addon.MessageOnUse'];
  updated.Addon = {
    ...(isSection(data.Addon) ? data.Addon : {}),
    MessageOnUse: after || 'none',
  };
  return updated;
}

function worldTick(value: unknown) {
  if (value === undefined) return 0;
  // The add-on accepts quoted whole ticks from older files.
  const tick =
    typeof value === 'string' && /^[+-]?\d+$/.test(value.trim())
      ? Number(value)
      : value;
  return typeof tick === 'number' &&
    Number.isInteger(tick) &&
    tick >= 0 &&
    tick <= 24000
    ? tick
    : null;
}

function parseDaylight(section: Group | null) {
  if (!section) return null;
  const start = worldTick(section.read('StartAllow'));
  const stop = worldTick(section.read('StopAllow'));
  const message = section.read('DenyMessage');
  if (
    start === null ||
    stop === null ||
    (message !== undefined && typeof message !== 'string')
  )
    return null;
  return {
    start,
    stop,
    denyMessage: message ?? 'You cannot use this portal at this time of day.',
  };
}

export type DaylightSettings = ReturnType<typeof parseDaylight>;

function editDaylight(data: Data, current: DaylightSettings) {
  const section = group(data, 'DayLightSensor');
  if (!section || !current) return data;
  const before = parseDaylight(section);
  if (!before) return data;
  const changes: Data = {};
  if (current.start !== before.start || current.stop !== before.stop) {
    changes.StartAllow = current.start;
    changes.StopAllow = current.stop;
  }
  if (current.denyMessage !== before.denyMessage)
    changes.DenyMessage = current.denyMessage;
  return section.update(changes);
}

export const weatherNames = ['clear', 'rain', 'thunder'] as const;

function parseWeather(section: Group | null) {
  if (!section) return null;
  const disabled = section.read('Disabled');
  const message = section.read('DenyMessage');
  if (message !== undefined && typeof message !== 'string') return null;
  const rule = {
    clear: false,
    rain: false,
    thunder: false,
    denyMessage: message ?? 'You cannot use this portal in this weather.',
  };
  if (disabled === undefined) return rule;
  for (const entry of Array.isArray(disabled) ? disabled : [disabled]) {
    if (typeof entry !== 'string') return null;
    for (const token of entry.toLowerCase().split(/[\s,;|]+/)) {
      if (!token || token === 'none') continue;
      if (token !== 'clear' && token !== 'rain' && token !== 'thunder')
        return null;
      rule[token] = true;
    }
  }
  return rule;
}

export type WeatherSettings = ReturnType<typeof parseWeather>;

function editWeather(data: Data, current: WeatherSettings) {
  const section = group(data, 'Weather');
  if (!section || !current) return data;
  const before = parseWeather(section);
  if (!before) return data;
  const changes: Data = {};
  if (weatherNames.some((name) => before[name] !== current[name])) {
    const disabled = weatherNames.filter((name) => current[name]);
    changes.Disabled = disabled.length ? disabled : 'none';
  }
  if (current.denyMessage !== before.denyMessage)
    changes.DenyMessage = current.denyMessage;
  return section.update(changes);
}

export const generatorModes = ['none', 'DEFAULT', 'VOID'] as const;
export const environments = ['NORMAL', 'NETHER', 'THE_END'] as const;
type Generator = {
  name: (typeof generatorModes)[number];
  environment: (typeof environments)[number];
  platform: boolean;
  seed: string;
};

export type GeneratorSettings = Generator | null;

export function validWorldSeed(text: string) {
  if (!/^[+-]?\d{1,19}$/.test(text.trim())) return false;
  const seed = BigInt(text);
  return BigInt.asIntN(64, seed) === seed;
}

export function invalidGeneratorTarget(
  rule: GeneratorSettings,
  destination: string
) {
  return (
    !!rule &&
    rule.name !== 'none' &&
    (!destination ||
      destination.trim() !== destination ||
      /\p{Cc}/u.test(destination))
  );
}

export function generatorIssue(rule: GeneratorSettings, destination: string) {
  if (!rule || rule.name === 'none') return '';
  if (invalidGeneratorTarget(rule, destination))
    return 'Enter a Target Dimension in Settings without extra spaces at either end or control characters.';
  if (rule.seed.trim() && !validWorldSeed(rule.seed))
    return 'Use a signed 64-bit whole number for the world seed or clear the field.';
  return '';
}

function parseGenerator(section: Group | null): GeneratorSettings {
  if (!section) return null;
  const name = section.read('Name') ?? 'none';
  const environment = section.read('Environment') ?? 'NORMAL';
  const platform = section.read('SpawnPlatform') ?? false;
  const seed = section.read('Seed');
  if (typeof name !== 'string' || typeof environment !== 'string') return null;
  const mode = generatorModes.find(
    (value) => value.toUpperCase() === name.trim().toUpperCase()
  );
  const env = environments.find(
    (value) => value === environment.trim().toUpperCase()
  );
  const enabled =
    typeof platform === 'string' ? platform.trim().toLowerCase() : platform;
  if (
    !mode ||
    !env ||
    (typeof enabled !== 'boolean' && enabled !== 'true' && enabled !== 'false')
  )
    return null;
  if (
    seed !== undefined &&
    !(typeof seed === 'number' && Number.isSafeInteger(seed)) &&
    !(typeof seed === 'string' && validWorldSeed(seed))
  )
    return null;
  return {
    name: mode,
    environment: env,
    platform: enabled === true || enabled === 'true',
    seed: String(seed ?? '').trim(),
  };
}

function editGenerator(data: Data, current: GeneratorSettings) {
  const section = group(data, 'WorldGenerator');
  if (!section || !current) return data;
  const before = parseGenerator(section);
  if (!before) return data;
  const changes: Data = {};
  if (current.name !== before.name) changes.Name = current.name;
  if (current.name !== 'none') {
    if (current.environment !== before.environment)
      changes.Environment = current.environment;
    if (current.name === 'VOID' && current.platform !== before.platform)
      changes.SpawnPlatform = current.platform;
    // Keep the full signed long as text, and remove a cleared seed so the server chooses.
    if (current.seed.trim() !== before.seed)
      changes.Seed = current.seed.trim() || undefined;
  }
  return section.update(changes);
}

export function addonFields(data: Data = {}) {
  return {
    permission: permissionSettings(data),
    daylight: parseDaylight(group(data, 'DayLightSensor')),
    weather: parseWeather(group(data, 'Weather')),
    generator: parseGenerator(group(data, 'WorldGenerator')),
    messageOnUse: messageOnUse(data),
  };
}

export function editAddons(data: Data, store: ReturnType<typeof addonFields>) {
  const withPermission = editPermission(data, store.permission);
  const withTime = editDaylight(withPermission, store.daylight);
  const withWeather = editWeather(withTime, store.weather);
  const withGenerator = editGenerator(withWeather, store.generator);
  return editMessage(withGenerator, store.messageOnUse);
}
