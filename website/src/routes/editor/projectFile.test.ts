import { expect, test, vi } from 'vite-plus/test';
import { type EditorState, createHistory, snapshot, step } from './history';
import { buildProject, initialDesign } from './project';
import {
  parseProject,
  savedProject,
  type PortalProject,
} from './projectSchema';
import { ProjectFileError, openProjectFile, projectFile } from './projectFile';
import { Settings } from './lib/settings';

function draft(): EditorState {
  return {
    ...initialDesign(null, 'draft'),
    particleFreq: 20,
    particleLayers: [],
    selectedParticleLayerId: null,
    addons: [{ name: 'Weather', enabled: false }],
  };
}

function populated(): EditorState {
  const design = draft();
  design.portalID = '海_gate';
  design.targetWorld = 'sky_world';
  design.portalEnabled = false;
  design.enableParticles = false;
  design.teleportDelay = 0;
  design.particleFreq = 7;
  design.addons[0].enabled = true;
  design.particleLayers.push({
    id: 'green',
    name: 'Green',
    section: 'portal',
    enabled: true,
    shape: { type: 'spiral', params: { density: 9, turns: 3, speed: 0 } },
    particle: { type: 'REDSTONE', color: { r: 0, g: 255, b: 0 }, size: 1.2 },
    animation: { rotate: false, rotateSpeed: 0, float: true },
    position: { x: 1, y: -2, z: 0 },
  });
  return design;
}

const source: PortalProject = {
  portalID: 'cloud',
  data: { 'Addon.Hidden.Key': ['foo', 'bar'], 'Portal.MaximumHeight': 35 },
  addons: ['Hidden'],
  maker: 'someone',
  id: 123,
  public: 1,
};

test('local files include advanced settings and layers without account data', async () => {
  const original = populated();
  const file = projectFile(original, source);
  expect(file.name).toBe('海_gate.dimensions.json');
  expect(file.type).toBe('application/json');
  expect(await file.text()).not.toContain('someone');
  const store = draft();
  await openProjectFile(file, store, createHistory());
  const saved = buildProject(store, null);
  expect(saved).toMatchObject({
    portalID: original.portalID,
    data: {
      ...source.data,
      'World.Name': 'sky_world',
      Enable: false,
      'Options.EnableParticles': false,
      'Options.TeleportDelay': 0,
    },
    particleLayers: original.particleLayers,
    particleFreq: 7,
    addons: ['Weather', 'Hidden'],
  });
  expect(store.portalEnabled).toBe(false);
  expect(store.selectedParticleLayerId).toBe('green');
  expect(saved).not.toHaveProperty('id');
  expect(saved).not.toHaveProperty('public');
  expect(Settings.toYaml(saved.data)).toContain('sky_world');
  expect(await projectFile(store, null).text()).toBe(await file.text());
});

test('opening a file is a single undoable edit and replaces hidden settings only in the draft', async () => {
  const store = draft();
  const history = createHistory();
  const before = snapshot(store);
  await openProjectFile(projectFile(populated(), null), store, history);
  const after = snapshot(store);
  expect(buildProject(store, source).data).not.toHaveProperty(
    'Addon.Hidden.Key'
  );
  expect(history.past).toEqual([before]);
  step(history, store, 'undo');
  expect(snapshot(store)).toEqual(before);
  expect(store.selectedParticleLayerId).toBeNull();
  expect(buildProject(store, source).data).toMatchObject(source.data);
  step(history, store, 'redo');
  expect(snapshot(store)).toEqual(after);
  expect(store.selectedParticleLayerId).toBe('green');
});

test('repeated layer IDs are disambiguated and empty designs stay empty', async () => {
  const data = populated();
  data.particleLayers.push({ ...data.particleLayers[0] });
  const store = draft();
  const history = createHistory();
  await openProjectFile(projectFile(data, null), store, history);
  expect(new Set(store.particleLayers.map((layer) => layer.id)).size).toBe(2);
  await openProjectFile(projectFile(draft(), null), store, history);
  expect(store.particleLayers).toEqual([]);
  expect(store.selectedParticleLayerId).toBeNull();
});

test('invalid versions, settings, names, nested unsafe keys and malformed files leave the draft unchanged', async () => {
  const store = draft();
  const history = createHistory();
  const before = snapshot(store);
  const valid = JSON.stringify(
    JSON.parse(await projectFile(populated(), null).text()) as unknown
  );
  for (const content of [
    'garbage',
    'null',
    '{}',
    valid.replace('"version":1', '"version":2'),
    valid.replace('"Enable":false', '"Enable":"false"'),
    valid.replace('"Portal.MinimumWidth":4', '"Portal.MinimumWidth":999'),
    valid.replace('"density":9', '"density":99999999'),
    valid.replace('海_gate', '../bad'),
    valid.replace('"data":{', '"data":{"Addon.X":{"__proto__":{"bad":true}},'),
    valid.replace('"spiral"', '"constructor"'),
  ]) {
    await expect(
      openProjectFile(new File([content], 'bad.json'), store, history)
    ).rejects.toThrow(ProjectFileError);
    expect(snapshot(store)).toEqual(before);
    expect(history).toEqual(createHistory());
  }
  expect(() => projectFile({ ...store, portalID: '../bad' }, null)).toThrow(
    ProjectFileError
  );
});

test('oversized files are declined before reading and a delayed read cannot undo new edits', async () => {
  const store = draft();
  const history = createHistory();
  const big = new File(['x'.repeat(1024 * 1024 + 1)], 'huge.json');
  const read = vi.spyOn(big, 'text');
  await expect(openProjectFile(big, store, history)).rejects.toThrow(/1 MiB/);
  expect(read).not.toHaveBeenCalled();
  const opening = openProjectFile(
    projectFile(populated(), null),
    store,
    history
  );
  store.portalID = 'changed';
  await expect(opening).rejects.toThrow(/design changed/);
  expect(store.portalID).toBe('changed');
  expect(history).toEqual(createHistory());
});

const portalYaml = `
# Server notes
configVersion: 4.0.0
Enable: false
DisplayName: Moon gate
Portal:
  Frame:
    Material: minecraft:glowstone
    Face: all
  InsideMaterial: water
  LighterMaterial: water_bucket
  InsideSprite: '<sprite:"minecraft:blocks":block/water_still>'
  MinimumWidth: 6
  MinimumHeight: 8
World:
  Name: 'on'
Options:
  TeleportDelay: 0
  EnableParticles: false
  ExitPortal:
    Enable: false
    FixedWidth: 8
  AllowedWorlds: ['all', '!end']
Addon:
  Particles: [stars, fire]
  HorizontalPortal: "true"
  Unbreakable: [ENTITY, PISTON]
  Custom:
    'name.with.dots': 12
`;

test('opening a server YAML replaces the draft once, keeps add-ons and round trips through JSON', async () => {
  const store = populated();
  const before = snapshot(store);
  const history = createHistory();
  const file = new File([portalYaml], 'moon.gate.yml');
  await openProjectFile(file, store, history);
  expect(store).toMatchObject({
    portalID: 'moon.gate',
    portalEnabled: false,
    orientation: 'horizontal',
    frameBlock: 'minecraft:glowstone',
    portalBlock: 'water',
    lighterBlock: 'water_bucket',
    width: 6,
    height: 8,
    targetWorld: 'on',
    allowedWorlds: 'all\n!end',
    teleportDelay: 0,
    enableParticles: false,
    exitPortalEnable: false,
    exitWidth: 9,
    exitHeight: null,
    particleLayers: [],
    selectedParticleLayerId: null,
    particleFreq: 20,
  });
  expect(history.past).toEqual([before]);
  const imported = snapshot(store);
  step(history, store, 'undo');
  expect(snapshot(store)).toEqual(before);
  step(history, store, 'redo');
  expect(snapshot(store)).toEqual(imported);
  store.targetWorld = 'sun';
  const reopened = draft();
  await openProjectFile(projectFile(store, null), reopened, createHistory());
  const output = Settings.toNested(buildProject(reopened, null).data);
  expect(output).toMatchObject({
    Enable: false,
    DisplayName: 'Moon gate',
    World: { Name: 'sun' },
    Portal: {
      Frame: { Material: 'minecraft:glowstone' },
      InsideMaterial: 'water',
      LighterMaterial: 'water_bucket',
      InsideSprite: '<sprite:"minecraft:blocks":block/water_still>',
    },
    Options: {
      AllowedWorlds: ['all', '!end'],
      ExitPortal: { Enable: false, FixedWidth: 8 },
    },
    Addon: {
      Particles: ['stars', 'fire'],
      HorizontalPortal: 'true',
      Unbreakable: ['ENTITY', 'PISTON'],
      Custom: { 'name.with.dots': 12 },
    },
  });
});

test('legacy YAML filenames retain the plugin ID and sparse files use server defaults', async () => {
  const store = draft();
  await openProjectFile(
    new File(
      ['Portal.Frame.Material: STONE\nOptions.BuildExitPortal: false\n'],
      'gate.yaml'
    ),
    store,
    createHistory()
  );
  expect(store).toMatchObject({
    portalID: 'gate.yaml',
    portalEnabled: true,
    width: 3,
    height: 4,
    targetWorld: 'world',
    exitPortalEnable: false,
  });
  expect(buildProject(store, null).data).toMatchObject({
    'Portal.ParticlesColor': '0;0;0',
    'Portal.MaximumWidth': 14,
    'Portal.MaximumHeight': 15,
    'Entities.Spawning.Delay': '5000-10000',
  });
});

test('invalid or unrelated YAML cannot replace a draft or change history', async () => {
  const store = populated();
  const before = snapshot(store);
  const history = createHistory();
  for (const content of [
    '',
    'null',
    '[]',
    'unrelated: config',
    'Portal: [',
    'Portal.Frame.Material: STONE\n---\nother: yes',
    portalYaml.replace('MinimumHeight: 8', 'MinimumHeight: 129'),
    portalYaml + 'a: &anchor [x]\nb: *anchor',
    portalYaml + 'a: &cycle [*cycle]',
    portalYaml + 'b: {<<: {foo: bar}}',
    portalYaml + 'x: !!binary YWJj',
    portalYaml + 'x: 2026-02-12',
    portalYaml + 'a: .inf',
    portalYaml + 'x: {constructor: {prototype: 1}}',
    portalYaml + 'x: ' + '['.repeat(50) + ']'.repeat(50),
    portalYaml + 'Enable: true',
  ]) {
    await expect(
      openProjectFile(new File([content], 'bad.yml'), store, history),
      content.slice(-65)
    ).rejects.toThrow(ProjectFileError);
    expect(snapshot(store)).toEqual(before);
    expect(history).toEqual(createHistory());
  }
  for (const name of ['.hidden.yml', '../file.yml', 'bad name.yml']) {
    await expect(
      openProjectFile(new File([portalYaml], name), store, history)
    ).rejects.toThrow(ProjectFileError);
  }
});

test('a maximum length server ID fits the backup filename without changing the stored ID', async () => {
  const store = draft();
  store.portalID = '海'.repeat(83) + 'ab';
  const file = projectFile(store, null);
  expect(new TextEncoder().encode(file.name).length).toBeLessThanOrEqual(255);
  expect(file.name).toMatch(/\.dimensions\.json$/);
  const copy = draft();
  await openProjectFile(file, copy, createHistory());
  expect(copy.portalID).toBe(store.portalID);
});

test('large server frames can be edited and saved up to the signed corner limit', async () => {
  const store = draft();
  const input = portalYaml
    .replace('MinimumHeight: 8', 'MinimumHeight: 128')
    .replace('MinimumWidth: 6', 'MinimumWidth: 76');
  await openProjectFile(new File([input], 'large.yml'), store, createHistory());
  expect(store.width).toBe(76);
  expect(store.height).toBe(128);
  const reopened = draft();
  await openProjectFile(projectFile(store, null), reopened, createHistory());
  expect(buildProject(reopened, null).data).toMatchObject({
    'Portal.MinimumWidth': 76,
    'Portal.MinimumHeight': 128,
    'Portal.MaximumHeight': 128,
  });
  store.fileBase = null;
  expect(buildProject(store, null).data['Portal.MaximumHeight']).toBe(128);
  for (const bad of [input.replace('128', '129'), input.replace('76', '129')])
    await expect(
      openProjectFile(new File([bad], 'too-big.yml'), store, createHistory())
    ).rejects.toThrow(ProjectFileError);
});

test('custom frame limits survive backup, restore and undo without narrowing the entrance', async () => {
  const store = draft();
  const limits = () => buildProject(store, source).data;
  const history = createHistory();
  expect(limits()['Portal.MaximumHeight']).toBe(35);
  store.maxWidth = 4;
  store.maxHeight = 5;
  expect(limits()).toMatchObject({
    'Portal.MaximumWidth': 4,
    'Portal.MaximumHeight': 5,
  });
  store.width = 10;
  expect(limits()['Portal.MaximumWidth']).toBe(10);
  store.width = 4;
  const file = projectFile(store, source);
  store.maxWidth = store.maxHeight = null;
  expect(limits()['Portal.MaximumWidth']).toBe(14);
  await openProjectFile(file, store, history);
  expect(limits()).toMatchObject({
    'Portal.MaximumWidth': 4,
    'Portal.MaximumHeight': 5,
  });
  step(history, store, 'undo');
  expect(limits()).toMatchObject({
    'Portal.MaximumWidth': 14,
    'Portal.MaximumHeight': 35,
  });
  step(history, store, 'redo');
  expect(limits()['Portal.MaximumHeight']).toBe(5);
});

test('editing a legacy light level to zero overrides it without losing other add-on options', async () => {
  const store = draft();
  const history = createHistory();
  const text = portalYaml.replace(
    'Addon:',
    'Addon:\n  LightAPI:\n    Level: 12\n    Other: note'
  );
  await openProjectFile(new File([text], 'glow.yml'), store, history);
  expect(store.lightLevel).toBe(12);
  expect(buildProject(store, null).data).not.toHaveProperty([
    'Options.LightLevel',
  ]);
  store.lightLevel = 0;
  const off = projectFile(store, null);
  step(history, store, 'undo');
  expect(store.lightLevel).toBe(12);
  const reopened = draft();
  await openProjectFile(off, reopened, createHistory());
  expect(reopened.lightLevel).toBe(0);
  expect(Settings.toNested(buildProject(reopened, null).data)).toMatchObject({
    Addon: { LightAPI: { Level: 12, Other: 'note' } },
    Options: { LightLevel: 0 },
  });
});

test('a single server world stays restricted through edits and backups', async () => {
  for (const name of ['My World', 'skip', '!End']) {
    const store = draft();
    const yaml = portalYaml.replace("['all', '!end']", "'" + name + "'");
    await openProjectFile(new File([yaml], 'gate.yml'), store, createHistory());
    expect(store.allowedWorlds).toBe(name);
    store.width = 8;
    const reopened = draft();
    await openProjectFile(projectFile(store, null), reopened, createHistory());
    expect(Settings.toNested(buildProject(reopened, null).data)).toMatchObject({
      Options: { AllowedWorlds: [name] },
    });
  }
});

test('changing the source world list is undoable and independent of the destination', async () => {
  const store = draft();
  const history = createHistory();
  await openProjectFile(new File([portalYaml], 'gate.yml'), store, history);
  store.allowedWorlds = 'Garden World\nNew World';
  const reopened = draft();
  await openProjectFile(projectFile(store, null), reopened, createHistory());
  expect(reopened.allowedWorlds).toBe(store.allowedWorlds);
  expect(reopened.targetWorld).toBe('on');
  step(history, store, 'undo');
  expect(store.allowedWorlds).toBe('all\n!end');
  store.allowedWorlds = '';
  expect(buildProject(store, null).data['Options.AllowedWorlds']).toEqual([]);
});

test('account drafts cannot remove multiple layers with a single selection', () => {
  const layers = populated().particleLayers;
  const particleLayers = [
    undefined,
    'layer-0',
    'layer-0',
    '  ',
    'layer-1',
    'layer-0-2',
  ].map((id, index) => ({ ...layers[0], name: 'Part ' + index, id }));
  const raw = JSON.stringify({ data: {}, particleLayers });
  const project = parseProject(raw);
  const loaded = project!.particleLayers!;
  const ids = loaded.map((layer) => layer.id);
  expect(ids.every((id) => id?.trim())).toBe(true);
  expect(new Set(ids).size).toBe(loaded.length);
  expect(ids[1]).toBe('layer-0');
  expect(ids[4]).toBe('layer-1');
  expect(ids[5]).toBe('layer-0-2');
  expect(
    loaded.filter((layer) => layer.id !== ids[2]).map((layer) => layer.name)
  ).toEqual(['Part 0', 'Part 1', 'Part 3', 'Part 4', 'Part 5']);
  const revision = savedProject(raw, 'draft')!;
  expect(savedProject(revision, 'draft')).toBe(revision);
  expect(parseProject(revision)?.particleLayers).toEqual(loaded);
});

test('quoted portal switches match server semantics without rewriting add-on text', async () => {
  const input = `
Enable: ' false '
Portal.Frame.Material: STONE
Options:
  EnableParticles: "FALSE"
  EnableEntitiesTeleport: 'true'
  EnableMobsTeleport: 'False'
  BuildExitPortal: 'false'
Addon:
  MessageOnUse: "false"
`;
  const store = draft();
  await openProjectFile(
    new File([input], 'switch.yml'),
    store,
    createHistory()
  );
  expect(store).toMatchObject({
    portalEnabled: false,
    enableParticles: false,
    entityTravel: { mode: 'allow', mobs: false },
    exitPortalEnable: false,
    messageOnUse: 'false',
  });
  await openProjectFile(
    new File([input + "Options.ExitPortal.Enable: 'true'\n"], 'modern.yaml'),
    store,
    createHistory()
  );
  expect(store.exitPortalEnable).toBe(true);
  expect(parseProject('{"data":{"Enable":"false"}}')).toBeNull();
});

test('quoted server integers keep sizes, delay and brightness without changing text', async () => {
  const yaml = `Portal:
  Frame:
    Material: STONE
  MinimumWidth: '6'
  MaximumWidth: " 17 "
Options:
  TeleportDelay: '0'
  ExitPortal.FixedWidth: '10'
Addon:
  LightAPI:
    Level: '12'
  Custom:
    Message: '000'
`;
  const store = draft();
  await openProjectFile(new File([yaml], 'gate.yml'), store, createHistory());
  expect(store).toMatchObject({
    width: 6,
    teleportDelay: 0,
    exitWidth: 11,
    lightLevel: 12,
  });
  expect(Settings.toNested(buildProject(store, null).data)).toMatchObject({
    Portal: { MaximumWidth: 17 },
    Addon: { Custom: { Message: '000' } },
  });
});

test('invalid portal integers fail before replacing the draft', async () => {
  for (const invalid of [
    'Options.TeleportDelay: 4294967296',
    'Portal.MaximumWidth: 10.5',
    'Options.ExitPortal.FixedWidth: "eight"',
    'Options.LightLevel: [1]',
  ]) {
    const store = draft();
    const before = snapshot(store);
    const yaml = 'Portal.Frame.Material: STONE\n' + invalid;
    await expect(
      openProjectFile(new File([yaml], 'gate.yml'), store, createHistory())
    ).rejects.toThrow(ProjectFileError);
    expect(snapshot(store)).toEqual(before);
  }
});

test('large world seeds survive YAML, backup and export without rounding', async () => {
  for (const seed of [
    '-9223372036854775808',
    '9223372036854775807',
    '9007199254740993',
  ]) {
    const yaml = `Portal.Frame.Material: STONE
Addon:
  WorldGenerator:
    Name: DEFAULT
    Seed: ${seed}
`;
    const store = draft();
    await openProjectFile(
      new File([yaml], 'world.yml'),
      store,
      createHistory()
    );
    const copy = draft();
    await openProjectFile(projectFile(store, null), copy, createHistory());
    const data = buildProject(copy, null).data;
    expect(Settings.toNested(data)).toMatchObject({
      Addon: { WorldGenerator: { Seed: seed } },
    });
    expect(Settings.toYaml(data)).toContain(seed);
  }
});

test('a bad world seed cannot replace a draft', async () => {
  for (const bad of [
    '9223372036854775808',
    "'-9223372036854775809'",
    '1.5',
    'true',
  ]) {
    const store = draft();
    const before = snapshot(store);
    const file = new File(
      ['Portal.Frame.Material: STONE\nAddon.WorldGenerator.Seed: ' + bad],
      'world.yml'
    );
    await expect(openProjectFile(file, store, createHistory())).rejects.toThrow(
      /seed/i
    );
    expect(snapshot(store)).toEqual(before);
  }
});
