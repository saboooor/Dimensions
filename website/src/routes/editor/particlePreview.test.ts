import { afterEach, expect, test, vi } from 'vite-plus/test';
import { Group } from 'three';
import { Presets } from './lib/presets';
import { Viewport } from './lib/viewport';
import { ParticlePreview } from './particlePreview';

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
