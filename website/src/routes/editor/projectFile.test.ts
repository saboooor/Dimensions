import { expect, test, vi } from 'vite-plus/test';
import { type EditorState, createHistory, snapshot, step } from './history';
import { buildProject, initialDesign } from './project';
import { type PortalProject } from './projectSchema';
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
  expect(snapshot(store)).toBe(before);
  expect(store.selectedParticleLayerId).toBeNull();
  expect(buildProject(store, source).data).toMatchObject(source.data);
  step(history, store, 'redo');
  expect(snapshot(store)).toBe(after);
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
    expect(snapshot(store)).toBe(before);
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
