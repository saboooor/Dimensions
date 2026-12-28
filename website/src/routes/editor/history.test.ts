import { expect, test } from 'vite-plus/test';
import { createHistory, record, shortcut, snapshot, step } from './history';
import { blockFilter } from './blockPage';
import { initialDesign } from './project';
import type { LayerData } from './lib/types';

function design() {
  return {
    ...initialDesign(null, 'gate'),
    frameBlock: 'OBSIDIAN',
    portalBlock: 'WATER',
    lighterBlock: 'STICK',
    width: 4,
    height: 5,
    targetWorld: 'end',
    teleportDelay: 0,
    enableParticles: true,
    exitPortalEnable: false,
    exitHeight: 6,
    particleFreq: 20,
    selectedParticleLayerId: 'first' as string | null,
    particleLayers: [
      {
        id: 'first',
        name: 'particles',
        section: 'portal',
        enabled: true,
        particle: { type: 'REDSTONE', size: 1, color: { r: 1, g: 2, b: 3 } },
        shape: { type: 'ring', params: { density: 10 } },
        animation: { rotate: false, rotateSpeed: 0, float: false },
        position: { x: 0, y: 0, z: 0 },
      },
    ] as LayerData[],
    addons: [{ name: 'Weather', enabled: false }],
    frameFilter: blockFilter(),
    activeTab: 'design',
    showConfigModal: false,
  };
}

test('only design edits enter history and nested values round trip', () => {
  const store = design();
  const history = createHistory();
  const initial = snapshot(store);
  record(history, initial);
  store.activeTab = 'particles';
  store.frameFilter.query = 'stone';
  store.frameFilter.page = 1;
  store.showConfigModal = true;
  record(history, snapshot(store));
  expect(history.past).toEqual([]);
  store.particleLayers[0].particle.color.g = 99;
  store.addons[0].enabled = true;
  store.portalEnabled = false;
  store.orientation = 'horizontal';
  store.exitWidth = 8;
  store.exitHeight = 12;
  store.targetWorld = 'new world';
  const changed = snapshot(store);
  record(history, changed);
  step(history, store, 'undo');
  expect(snapshot(store)).toEqual(initial);
  expect(store.portalEnabled).toBe(true);
  expect(store.orientation).toBe('vertical');
  expect(store.exitWidth).toBeNull();
  expect(store.exitHeight).toBe(6);
  expect(store.activeTab).toBe('particles');
  expect(store.frameFilter).toEqual({ query: 'stone', page: 1 });
  expect(store.showConfigModal).toBe(true);
  record(history, snapshot(store));
  step(history, store, 'redo');
  expect(snapshot(store)).toEqual(changed);
  expect(store.portalEnabled).toBe(false);
  expect(store.orientation).toBe('horizontal');
  expect(store.exitWidth).toBe(8);
  expect(store.exitHeight).toBe(12);
  expect(store.particleLayers[0].particle.color.g).toBe(99);
});

test('new edits drop redo and layer selection stays valid', () => {
  const store = design();
  const history = createHistory();
  record(history, snapshot(store));
  store.particleLayers = [];
  store.selectedParticleLayerId = null;
  step(history, store, 'undo');
  expect(store.selectedParticleLayerId).toBe('first');
  step(history, store, 'redo');
  expect(store.selectedParticleLayerId).toBeNull();
  step(history, store, 'undo');
  store.width = 8;
  step(history, store, 'redo');
  expect(history.future).toEqual([]);
  expect(store.width).toBe(8);
  expect(store.particleLayers).toHaveLength(1);
});

test('retains fifty undo steps and respects empty boundaries', () => {
  const store = design();
  const history = createHistory();
  for (let i = 0; i <= 70; i++) {
    store.portalID = String(i);
    record(history, snapshot(store));
  }
  expect(history.past).toHaveLength(50);
  for (let i = 0; i < 55; i++) step(history, store, 'undo');
  expect(store.portalID).toBe('20');
  for (let i = 0; i < 55; i++) step(history, store, 'redo');
  expect(store.portalID).toBe('70');
});

test('Windows and Mac shortcuts leave native text editing intact', () => {
  const key = (options: object) =>
    shortcut({ key: 'z', ctrlKey: true, ...options } as KeyboardEvent);
  expect(key({})).toBe('undo');
  expect(key({ key: 'y' })).toBe('redo');
  expect(key({ ctrlKey: false, metaKey: true, shiftKey: true, key: 'Z' })).toBe(
    'redo'
  );
  for (const options of [
    { ctrlKey: false },
    { altKey: true },
    { isComposing: true },
    { defaultPrevented: true },
    { target: { isContentEditable: true } },
    { target: { closest: () => ({}) } },
  ])
    expect(key(options)).toBeUndefined();
});

test('particle position and animation edits survive undo and redo', () => {
  const store = design();
  const history = createHistory();
  record(history, snapshot(store));
  const layer = store.particleLayers[0];
  layer.position = { x: -1.5, y: 3, z: 0.25 };
  layer.animation = { rotate: true, rotateSpeed: -2, float: true };
  const changed = structuredClone(layer);
  step(history, store, 'undo');
  expect(store.particleLayers[0].position).toEqual({ x: 0, y: 0, z: 0 });
  expect(store.particleLayers[0].animation.rotate).toBe(false);
  step(history, store, 'redo');
  expect(store.particleLayers[0]).toEqual(changed);
});

test('history reuses imported settings but distinguishes files even with identical visible fields', () => {
  const base = JSON.stringify({
    data: { Addon: { Script: 'x'.repeat(900 * 1024) } },
  });
  const store = { ...design(), fileBase: base };
  const history = createHistory();
  for (let i = 0; i < 30; i++) {
    store.width = i + 4;
    record(history, snapshot(store));
  }
  expect(history.past).toHaveLength(29);
  for (const entry of history.past) {
    expect(entry.fileBase).toBe(base);
    expect(entry.design.length).toBeLessThan(4096);
  }
  record(history, snapshot(store));
  expect(history.past).toHaveLength(29);
  const other = JSON.stringify({ data: { Addon: { Script: 'other' } } });
  store.fileBase = other;
  step(history, store, 'undo');
  expect(store.fileBase).toBe(base);
  expect(store.width).toBe(33);
  step(history, store, 'redo');
  expect(store.fileBase).toBe(other);
  expect(store.width).toBe(33);
});
