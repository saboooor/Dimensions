import { expect, test } from 'vite-plus/test';
import { createHistory, record, snapshot, step } from './history';
import { Settings } from './lib/settings';
import { buildProject, initialDesign } from './project';
import { load, YAML11_SCHEMA } from 'js-yaml';
import { parseProject } from './projectSchema';

function draft(options: Record<string, unknown> = {}) {
  const base = parseProject(
    JSON.stringify({
      data: { Options: options, Entities: { Transformation: ['PIG->COW'] } },
    })
  )!;
  const store = {
    ...initialDesign(base, 'gate'),
    addons: [],
    selectedParticleLayerId: null,
    particleLayers: [],
    particleFreq: 20,
  };
  const build = () => buildProject(store, base);
  const yaml = () =>
    load(Settings.toYaml(build().data), { schema: YAML11_SCHEMA });
  return { store, build, yaml };
}

test('a new portal follows the server default until the author chooses an override', () => {
  const { store, yaml } = draft();
  expect(store.entityTravel).toEqual({ mode: 'default', mobs: true });
  expect(yaml()).not.toHaveProperty('Options.EnableEntitiesTeleport');
  expect(yaml()).not.toHaveProperty('Options.EnableMobsTeleport');
  store.entityTravel!.mode = 'allow';
  store.entityTravel!.mobs = false;
  expect(yaml()).toMatchObject({
    Options: { EnableEntitiesTeleport: true, EnableMobsTeleport: false },
  });
  store.entityTravel!.mode = 'block';
  expect(yaml()).toMatchObject({
    Options: { EnableEntitiesTeleport: false, EnableMobsTeleport: false },
  });
  store.entityTravel!.mode = 'default';
  expect(yaml()).not.toHaveProperty('Options.EnableEntitiesTeleport');
  expect(yaml()).toMatchObject({ Options: { EnableMobsTeleport: false } });
});

test('undo and redo retain the choice to inherit while preserving other entity options', () => {
  const { store, build, yaml } = draft({
    EnableEntitiesTeleport: false,
    EnableMobsTeleport: false,
  });
  const history = createHistory();
  record(history, snapshot(store));
  store.entityTravel!.mode = 'default';
  store.entityTravel!.mobs = true;
  step(history, store, 'undo');
  expect(store.entityTravel).toEqual({ mode: 'block', mobs: false });
  step(history, store, 'redo');
  expect(yaml()).toMatchObject({
    Options: { EnableMobsTeleport: true },
    Entities: { Transformation: ['PIG->COW'] },
  });
  expect(yaml()).not.toHaveProperty('Options.EnableEntitiesTeleport');
  const saved = parseProject(JSON.stringify(build()));
  expect(initialDesign(saved, 'gate').entityTravel).toEqual({
    mode: 'default',
    mobs: true,
  });
});

test('unrecognized imported travel rules stay read-only', () => {
  for (const key of ['EnableEntitiesTeleport', 'EnableMobsTeleport']) {
    const { store, yaml } = draft({ [key]: 'custom' });
    expect(store.entityTravel).toBeNull();
    expect(yaml()).toHaveProperty('Options.' + key, 'custom');
  }
});
