import { afterEach, expect, test, vi } from 'vite-plus/test';
import { Group } from 'three';
import { Presets } from './lib/presets';
import { Viewport } from './lib/viewport';
import { canRotate, ParticlePreview } from './particlePreview';

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

function setup() {
  const pending = new Map<number, FrameRequestCallback>();
  let id = 0;
  vi.stubGlobal('requestAnimationFrame', (cb: FrameRequestCallback) => {
    pending.set(id, cb);
    return id++;
  });
  vi.stubGlobal('cancelAnimationFrame', (key: number) => pending.delete(key));
  const tick = (now: number) => {
    for (const [key, callback] of Array.from(pending)) {
      pending.delete(key);
      callback(now);
    }
  };
  const view = new Viewport();
  view.particleGroup = new Group();
  const layers = structuredClone(Presets.definitions['Flame Border'].layers);
  const preview = new ParticlePreview(view, () => layers);
  const update = vi.spyOn(view, 'updateParticles');
  return { preview, view, layers, pending, tick, update };
}

test('pause holds the exact displayed random points and stepping advances one server tick', () => {
  const { preview, view, pending, tick, update } = setup();
  preview.sync(false);
  preview.sync(false);
  expect(pending.size).toBe(1);
  tick(0);
  tick(500);
  const before = view.captureParticles();
  expect(before[0].points.length).toBeGreaterThan(0);
  preview.sync(true);
  for (let i = 0; i < 120; i++) tick(520 + i * 16);
  expect(pending.size).toBe(0);
  expect(update).toHaveBeenCalledTimes(2);
  expect(view.captureParticles()).toEqual(before);
  preview.step();
  expect(update.mock.lastCall?.[1]).toBeCloseTo(0.55);
  preview.sync(false);
  preview.step();
  expect(update).toHaveBeenCalledTimes(3);
  tick(100000);
  tick(100050);
  expect(update.mock.lastCall?.[1]).toBeCloseTo(0.6);
  preview.stop();
  expect(pending.size).toBe(0);
  expect(view.captureParticles()).toHaveLength(0);
});

test('pausing before the first frame handles request zero and reflects edits once while idle', () => {
  const { preview, view, layers, pending, update } = setup();
  preview.sync(false);
  preview.sync(true);
  expect(pending.size).toBe(0);
  expect(update.mock.lastCall?.[1]).toBe(0);
  preview.step();
  layers[0].particle.size = 3;
  preview.sync(true);
  expect(view.captureParticles()[0].particle.size).toBe(3);
  expect(update.mock.lastCall?.[1]).toBeCloseTo(0.05);
  preview.stop();
  preview.stop();
  preview.step();
  expect(update).toHaveBeenCalledTimes(3);
  preview.sync(true);
  expect(update.mock.lastCall?.[1]).toBe(0);
  preview.stop();
});

test('a stationary layer only redraws for edits and wakes immediately when motion starts', () => {
  const { preview, view, layers, pending, tick, update } = setup();
  layers[0] = structuredClone(Presets.definitions['Pink Ring'].layers[0]);
  preview.sync(false);
  for (let i = 0; i < 120; i++) tick(i * 16);
  expect(update).toHaveBeenCalledTimes(1);
  expect(pending.size).toBe(0);
  preview.step();
  expect(update).toHaveBeenCalledTimes(1);
  layers[0].position.x = 2;
  preview.sync(false);
  expect(update).toHaveBeenCalledTimes(2);
  expect(view.captureParticles()[0].points[0].x).toBeCloseTo(3.5);
  layers[0].shape.params.speed = 1;
  preview.sync(false);
  tick(3000);
  tick(3500);
  expect(pending.size).toBe(1);
  expect(view.captureParticles()[0].points[0].x).toBeLessThan(3.5);
  layers[0].shape.params.speed = 0;
  preview.sync(false);
  expect(pending.size).toBe(0);
  expect(view.captureParticles()[0].points[0].x).toBeCloseTo(3.5);
  preview.stop();
});

test('only visible motion keeps playback running, including omitted shape defaults', () => {
  const { preview, layers, pending } = setup();
  const layer = layers[0];
  for (const type of [
    'ring',
    'spiral',
    'helix',
    'vortex',
    'rain',
    'random',
    'border',
    'custom',
  ]) {
    layer.shape = { type, params: { speed: 0, offsetRange: 0 } };
    preview.sync(false);
    expect(pending.size).toBe(0);
    layer.animation.float = true;
    preview.sync(false);
    expect(pending.size).toBe(1);
    layer.animation.float = false;
    layer.shape.params = {};
    preview.sync(false);
    expect(pending.size).toBe(
      ['ring', 'custom', 'random'].includes(type) ? 0 : 1
    );
  }
  layer.shape = { type: 'ring', params: {} };
  layer.animation = { rotate: true, rotateSpeed: 1, float: false };
  preview.sync(false);
  expect(pending.size).toBe(1);
  layer.enabled = false;
  preview.sync(false);
  expect(pending.size).toBe(0);
  preview.stop();
});

test('rotation controls are offered only on shapes that turn in the preview', () => {
  const { view, layers } = setup();
  const layer = layers[0];
  layer.animation = { rotate: true, rotateSpeed: -Math.PI, float: false };
  layer.position = { x: 0.25, y: -1, z: 2 };
  for (const type of [
    'ring',
    'vortex',
    'helix',
    'spiral',
    'rain',
    'border',
    'random',
    'custom',
  ]) {
    layer.shape = { type, params: { speed: 0, offsetRange: 0 } };
    view.updateParticles(layers, 0);
    const start = view.captureParticles();
    view.updateParticles(layers, 0.5);
    const turned = view.captureParticles();
    if (canRotate(type)) expect(turned).not.toEqual(start);
    else expect(turned).toEqual(start);
    if (type === 'ring') {
      expect(start[0].points[0]).toEqual({ x: 1.75, y: -1, z: 2 });
      expect(turned[0].points[0]).toEqual({ x: 0.25, y: -2.5, z: 2 });
    }
  }
});
