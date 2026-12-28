import { expect, test } from 'vite-plus/test';
import { generatorIssue, validWorldSeed } from './addonSettings';
import { load, YAML11_SCHEMA } from 'js-yaml';
import { createHistory, record, snapshot, step } from './history';
import { Settings } from './lib/settings';
import { buildProject, initialDesign } from './project';
import { openProjectFile, projectFile } from './projectFile';
import { savedProject, parseProject } from './projectSchema';

function draft(data: Record<string, unknown> = {}) {
  const base = { data, addons: ['Permissions'] };
  const store = {
    ...initialDesign(base, 'gate'),
    selectedParticleLayerId: null,
    addons: [{ name: 'Permissions', enabled: true }],
    particleLayers: [],
    particleFreq: 20,
  };
  const build = () => buildProject(store, base);
  const yaml = () =>
    load(Settings.toYaml(build().data), { schema: YAML11_SCHEMA });
  return { store, build, yaml };
}

test('the checklist alone adds no server requirement and edits are undoable', () => {
  const { store, yaml, build } = draft();
  const history = createHistory();
  record(history, snapshot(store));
  expect(yaml()).not.toHaveProperty('Addon');
  store.permission!.node = '  dimensions.garden  ';
  store.permission!.denyMessage = '&cMembers only';
  store.orientation = 'both';
  expect(yaml()).toMatchObject({
    Addon: {
      HorizontalPortal: 'both',
      Permission: { Node: 'dimensions.garden', DenyMessage: '&cMembers only' },
    },
  });
  expect(build().addons).toEqual(['Permissions']);
  step(history, store, 'undo');
  expect(yaml()).not.toHaveProperty('Addon');
  step(history, store, 'redo');
  expect(store.permission?.denyMessage).toBe('&cMembers only');
  expect(store.permission?.node).toBe('  dimensions.garden  ');
});

test('permission edits preserve other add-ons, sibling options and the source object', () => {
  const permission = { Node: 'dim.old', DenyMessage: 'original', Other: 9 };
  for (const data of [
    { Addon: { Permission: permission } },
    { 'Addon.Permission': permission },
    {
      'Addon.Permission.Node': 'dim.old',
      'Addon.Permission.DenyMessage': 'original',
      'Addon.Permission.Other': 9,
    },
    {
      Addon: {
        'Permission.Node': 'dim.old',
        'Permission.DenyMessage': 'original',
        Permission: { Other: 9 },
      },
    },
  ]) {
    const original = { ...data, 'Addon.Custom.Keep': ['yes'] };
    const before = JSON.stringify(original);
    const { store, build, yaml } = draft(original);
    expect(store.permission).toEqual({
      node: 'dim.old',
      denyMessage: 'original',
    });
    expect(build().data).toMatchObject(original);
    store.permission!.node = '';
    store.permission!.denyMessage = 'skip';
    store.orientation = 'horizontal';
    expect(yaml()).toMatchObject({
      Addon: {
        Permission: { Node: 'none', DenyMessage: 'skip', Other: 9 },
        Custom: { Keep: ['yes'] },
        HorizontalPortal: 'true',
      },
    });
    expect(JSON.stringify(original)).toBe(before);
    const saved = savedProject(JSON.stringify(build()), 'gate')!;
    expect(initialDesign(parseProject(saved), 'gate').permission).toEqual({
      node: '',
      denyMessage: 'skip',
    });
    expect(savedProject(saved, 'gate')).toBe(saved);
  }
});

test('unsupported permissions stay unchanged and never turn into an open rule', () => {
  for (const data of [
    { Addon: 42 },
    { Addon: { Permission: 'custom' } },
    { Addon: { Permission: { Node: false } } },
    { Addon: { Permission: { Node: ' ' } } },
    { 'Addon.Permission.DenyMessage': ['custom'] },
    { 'Addon.Permission': {}, Addon: { Permission: { Node: 'keep' } } },
  ]) {
    const { store, build } = draft(data);
    expect(store.permission).toBeNull();
    expect(build().data).toMatchObject(data);
  }
});

test('silent denial survives opening YAML and a local project file', async () => {
  const { store } = draft();
  const input =
    'Portal:\n  Frame:\n    Material: STONE\nAddon:\n  Permission:\n    Node: "on"\n    DenyMessage: ""\n';
  await openProjectFile(new File([input], 'shop.yml'), store, createHistory());
  expect(store.permission).toEqual({ node: 'on', denyMessage: '' });
  const next = draft().store;
  await openProjectFile(projectFile(store, null), next, createHistory());
  expect(next.permission).toEqual(store.permission);
  expect(Settings.toNested(buildProject(next, null).data)).toMatchObject({
    Addon: { Permission: { Node: 'on', DenyMessage: '' } },
  });
});

test('edit a multiline success message alongside permission and orientation settings', () => {
  const { store, yaml, build } = draft({
    Addon: { MessageOnUse: 'old', Keep: true },
  });
  const history = createHistory();
  record(history, snapshot(store));
  expect(store.messageOnUse).toBe('old');
  store.permission!.node = 'dim.member';
  store.orientation = 'horizontal';
  store.messageOnUse = '&aWelcome\n  Enjoy your stay!';
  expect(yaml()).toMatchObject({
    Addon: {
      Permission: { Node: 'dim.member' },
      HorizontalPortal: 'true',
      Keep: true,
      MessageOnUse: store.messageOnUse,
    },
  });
  const raw = savedProject(JSON.stringify(build()), 'gate');
  expect(initialDesign(parseProject(raw!), 'gate').messageOnUse).toBe(
    store.messageOnUse
  );
  step(history, store, 'undo');
  expect(store.messageOnUse).toBe('old');
  step(history, store, 'redo');
  expect(store.messageOnUse).toBe('&aWelcome\n  Enjoy your stay!');
});

test('clear an existing message without overwriting unsupported settings or losing literal text', () => {
  const { store, yaml } = draft({ 'Addon.MessageOnUse': 'original' });
  for (const message of ['', '  ', ' nOnE ']) {
    store.messageOnUse = message;
    expect(yaml()).toMatchObject({ Addon: { MessageOnUse: 'none' } });
  }
  store.messageOnUse = 'skip';
  expect(yaml()).toMatchObject({ Addon: { MessageOnUse: 'skip' } });
  for (const value of [true, ['one', 'two'], { custom: 42 }]) {
    const existing = draft({ Addon: { MessageOnUse: value } });
    expect(existing.store.messageOnUse).toBeNull();
    expect(existing.yaml()).toMatchObject({ Addon: { MessageOnUse: value } });
  }
});

test('a daylight rule can wrap tick zero, coexist with permission edits and be undone', () => {
  const { store, yaml, build } = draft();
  const history = createHistory();
  record(history, snapshot(store));
  const rule = store.daylight!;
  rule.start = 20000;
  rule.stop = 6000;
  rule.denyMessage = '&cWait until night.';
  store.permission!.node = 'dim.night';
  expect(yaml()).toMatchObject({
    Addon: {
      DayLightSensor: {
        StartAllow: 20000,
        StopAllow: 6000,
        DenyMessage: '&cWait until night.',
      },
      Permission: { Node: 'dim.night' },
    },
  });
  const saved = parseProject(savedProject(JSON.stringify(build()), 'gate')!);
  expect(initialDesign(saved, 'gate').daylight).toEqual(rule);
  step(history, store, 'undo');
  expect(yaml()).not.toHaveProperty('Addon');
  step(history, store, 'redo');
  expect(store.daylight).toEqual(rule);
});

test('legacy time strings stay intact until edited and resetting writes equal ticks', () => {
  const data = {
    'Addon.DayLightSensor.StartAllow': ' 12000 ',
    'Addon.DayLightSensor.StopAllow': '24000',
    Addon: { DayLightSensor: { Extra: 5 } },
  };
  const { store, yaml, build } = draft(data);
  expect(store.daylight).toMatchObject({ start: 12000, stop: 24000 });
  expect(build().data).toMatchObject(data);
  store.daylight!.start = 0;
  store.daylight!.stop = 0;
  expect(yaml()).toMatchObject({
    Addon: { DayLightSensor: { StartAllow: 0, StopAllow: 0, Extra: 5 } },
  });
});

test('unsupported time values never get silently interpreted as always open', () => {
  for (const value of [-1, 1.5, '07:00', '', false, 24001, {}]) {
    const { store, build } = draft({
      Addon: { DayLightSensor: { StartAllow: value } },
    });
    expect(store.daylight).toBeNull();
    expect(build().data).toMatchObject({
      Addon: { DayLightSensor: { StartAllow: value } },
    });
  }
});

test('weather checks accept lists or delimited text and preserve unedited values', () => {
  for (const value of [
    ['RAIN', 'Thunder'],
    'RAIN | Thunder',
    'rain;thunder',
    'rain, THUNDER',
    'none rain rain Thunder',
  ]) {
    const original = {
      Addon: { Weather: { Disabled: value, Extra: 4 }, Other: 'keep' },
    };
    const { store, build, yaml } = draft(original);
    expect(store.weather).toMatchObject({
      clear: false,
      rain: true,
      thunder: true,
    });
    expect(build().data).toMatchObject(original);
    store.weather!.rain = false;
    store.weather!.denyMessage = '&cStorms';
    expect(yaml()).toMatchObject({
      Addon: {
        Weather: { Disabled: ['thunder'], DenyMessage: '&cStorms', Extra: 4 },
        Other: 'keep',
      },
    });
    store.weather!.thunder = false;
    expect(yaml()).toHaveProperty('Addon.Weather.Disabled', 'none');
  }
});

test('weather restrictions remain independent of time and permission rules through undo and save', () => {
  const { store, yaml, build } = draft({ 'Addon.Weather.Disabled': 'none' });
  const history = createHistory();
  record(history, snapshot(store));
  store.weather!.clear = true;
  store.weather!.rain = true;
  store.daylight!.stop = 6000;
  store.permission!.node = 'dim.storm';
  expect(yaml()).toMatchObject({
    Addon: {
      Weather: { Disabled: ['clear', 'rain'] },
      DayLightSensor: { StopAllow: 6000 },
      Permission: { Node: 'dim.storm' },
    },
  });
  const saved = parseProject(savedProject(JSON.stringify(build()), 'gate')!);
  expect(initialDesign(saved, 'gate').weather).toEqual(store.weather);
  step(history, store, 'undo');
  expect(store.weather).toMatchObject({
    clear: false,
    rain: false,
    thunder: false,
  });
  step(history, store, 'redo');
  expect(store.weather).toMatchObject({
    clear: true,
    rain: true,
    thunder: false,
  });
});

test('unrecognized weather rules stay intact', () => {
  for (const value of [['rain', true], 'rainfall', {}, 0]) {
    const original = { 'Addon.Weather.Disabled': value };
    const { store, build } = draft(original);
    expect(store.weather).toBeNull();
    expect(build().data).toMatchObject(original);
  }
});

test('creating a VOID destination is opt-in, undoable and backed up with its exact seed', async () => {
  const { store, build, yaml } = draft();
  expect(store.generator?.name).toBe('none');
  expect(yaml()).not.toHaveProperty('Addon');
  const history = createHistory();
  record(history, snapshot(store));
  store.targetWorld = 'sky';
  Object.assign(store.generator!, {
    name: 'VOID',
    environment: 'THE_END',
    platform: true,
    seed: '9223372036854775807',
  });
  record(history, snapshot(store));
  expect(yaml()).toMatchObject({
    World: { Name: 'sky' },
    Addon: {
      WorldGenerator: {
        Name: 'VOID',
        Environment: 'THE_END',
        SpawnPlatform: true,
        Seed: '9223372036854775807',
      },
    },
  });
  expect(build().addons).toEqual(['Permissions']);
  const copy = draft().store;
  await openProjectFile(projectFile(store, null), copy, createHistory());
  expect(copy.generator).toEqual(store.generator);
  step(history, store, 'undo');
  expect(yaml()).not.toHaveProperty('Addon');
  step(history, store, 'redo');
  expect(store.generator).toEqual(copy.generator);
});

test('generator edits preserve custom siblings and clearing the seed removes the old key', () => {
  for (const source of [
    {
      Addon: {
        WorldGenerator: {
          Name: 'void',
          Seed: '5',
          SpawnPlatform: 'TRUE',
          Other: 3,
        },
      },
    },
    {
      'Addon.WorldGenerator': {
        Name: 'void',
        Seed: 5,
        SpawnPlatform: true,
        Other: 3,
      },
    },
    {
      'Addon.WorldGenerator.Name': 'void',
      'Addon.WorldGenerator.Seed': 5,
      'Addon.WorldGenerator.SpawnPlatform': true,
      'Addon.WorldGenerator.Other': 3,
    },
  ]) {
    const before = JSON.stringify(source);
    const { store, build, yaml } = draft(source);
    expect(build().data).toMatchObject(source);
    expect(store.generator).toMatchObject({
      name: 'VOID',
      seed: '5',
      platform: true,
    });
    store.generator!.platform = false;
    store.generator!.seed = '';
    store.generator!.environment = 'NETHER';
    expect(yaml()).toMatchObject({
      Addon: {
        WorldGenerator: {
          Other: 3,
          Environment: 'NETHER',
          SpawnPlatform: false,
        },
      },
    });
    expect(yaml()).not.toHaveProperty('Addon.WorldGenerator.Seed');
    store.generator!.name = 'none';
    expect(yaml()).toMatchObject({
      Addon: { WorldGenerator: { Name: 'none', Other: 3 } },
    });
    expect(JSON.stringify(source)).toBe(before);
  }
});

test('unknown generator settings stay read-only', () => {
  for (const data of [
    { Addon: { WorldGenerator: { Name: 'custom' } } },
    { Addon: { WorldGenerator: { Environment: 'modded' } } },
    { 'Addon.WorldGenerator.Seed': false },
    { 'Addon.WorldGenerator.SpawnPlatform': 'maybe' },
    { 'Addon.WorldGenerator': 'custom' },
  ]) {
    const { store, build } = draft(data);
    expect(store.generator).toBeNull();
    store.width = 5;
    expect(build().data).toMatchObject(data);
  }
});

test('an active generator needs a target and accepts only signed long seeds or an empty field', () => {
  const { store } = draft();
  const rule = store.generator!;
  expect(generatorIssue(rule, '')).toBe('');
  rule.name = 'DEFAULT';
  for (const value of [
    '  ',
    ' garden',
    'garden ',
    'garden\ntest',
    'garden\ttest',
  ])
    expect(generatorIssue(rule, value)).toMatch(/Target/);
  expect(generatorIssue(rule, 'sky garden')).toBe('');
  expect(generatorIssue(rule, 'garden')).toBe('');
  for (const value of [
    '0',
    ' -9223372036854775808 ',
    '9223372036854775807',
    '+123',
  ])
    expect(validWorldSeed(value)).toBe(true);
  for (const value of [
    '9223372036854775808',
    '-9223372036854775809',
    '2.5',
    '1e3',
    '-',
    'text',
  ]) {
    rule.seed = value;
    expect(generatorIssue(rule, 'garden')).toMatch(/seed/);
  }
});
