import { strFromU8, unzipSync } from 'fflate';
import { load } from 'js-yaml';
import { Group, type Points } from 'three';
import { expect, test } from 'vite-plus/test';
import { particleTypes, serverParticleType } from './layers';
import { Presets } from './lib/presets';
import type { ParticleFrame } from './lib/types';
import { Viewport } from './lib/viewport';
import { particleBundle, ParticlePackError } from './particlePack';

function dust(): ParticleFrame {
  return {
    particle: { type: 'REDSTONE', color: { r: 255, g: 30, b: 0 }, size: 1.5 },
    points: [{ x: 1.25, y: -2 / 3, z: 0 }],
  };
}

async function unpack(file: File) {
  const bytes = unzipSync(new Uint8Array(await file.arrayBuffer()));
  return Object.fromEntries(
    Object.entries(bytes).map(([key, value]) => [key, load(strFromU8(value))])
  );
}

test('a linked ZIP preserves hidden settings and existing packs without editing the draft', async () => {
  const data = {
    'World.Name': 'on',
    'Options.EnableParticles': false,
    'Addon.Particles': ['stars'],
    'Addon.Other.X': 3,
  };
  const { file, count } = particleBundle('海_gate', data, 7, [dust()]);
  expect(count).toBe(1);
  expect(file.name).toBe('海_gate-particles.zip');
  expect(file.type).toBe('application/zip');
  expect(await unpack(file)).toEqual({
    'Portals/海_gate.yml': {
      World: { Name: 'on' },
      Options: { EnableParticles: false },
      Addon: { Particles: ['stars', '海_gate-particles'], Other: { X: 3 } },
    },
    'ParticlePacks/海_gate-particles.yml': {
      start: ['frequency = 7'],
      portal: {
        play: [
          'playLocal DUST 1.25 -0.666667 0 1 0 0 0 DustOptions(Color(255,30,0),1.5)',
        ],
      },
    },
  });
  expect(data['Addon.Particles']).toEqual(['stars']);
  const nested = { Addon: { Particles: ['gate-particles'], Other: false } };
  const repeat = await unpack(
    particleBundle('gate', nested, 20, [dust()]).file
  );
  expect(repeat['Portals/gate.yml']).toEqual(nested);
});

test('captures visible floating and random points once, independently of subsequent edits', () => {
  const view = new Viewport();
  view.particleGroup = new Group();
  const layers = structuredClone([
    ...Presets.definitions.Fireflies.layers,
    ...Presets.definitions['Flame Border'].layers,
  ]);
  layers.unshift({ ...layers[0], enabled: false });
  view.updateParticles(layers, 0.8);
  const frame = view.captureParticles();
  expect(frame).toHaveLength(2);
  expect(frame[0].particle.type).toBe('REDSTONE');
  expect(frame[1].particle.type).toBe('FLAME');
  for (const [index, cloud] of (
    view.particleGroup.children as Points[]
  ).entries()) {
    const positions = cloud.geometry.getAttribute('position');
    expect(frame[index].points).toHaveLength(positions.count);
    for (const [i, point] of frame[index].points.entries()) {
      expect(point).toEqual({
        x: positions.getX(i),
        y: positions.getY(i),
        z: positions.getZ(i),
      });
    }
  }
  const copy = structuredClone(frame);
  layers[1].particle.color.r = 2;
  view.updateParticles(layers, 2);
  view.clearParticles();
  expect(view.captureParticles()).toEqual([]);
  expect(frame).toEqual(copy);
});

test('every nonempty preset exports one local command per visible point', async () => {
  const view = new Viewport();
  view.particleGroup = new Group();
  const types = new Set<string>();
  for (const preset of Object.values(Presets.definitions)) {
    if (!preset.layers.length) continue;
    view.updateParticles(preset.layers, 1);
    const frame = view.captureParticles();
    const { file, count } = particleBundle('gate', {}, preset.frequency, frame);
    const files = await unpack(file);
    const pack = files['ParticlePacks/gate-particles.yml'] as {
      portal: { play: string[] };
    };
    expect(count).toBe(
      frame.reduce((total, layer) => total + layer.points.length, 0)
    );
    expect(pack.portal.play).toHaveLength(count);
    for (const command of pack.portal.play) {
      const fields = command.split(' ');
      expect(fields[0]).toBe('playLocal');
      expect(fields).toHaveLength(fields[1] === 'DUST' ? 10 : 9);
      types.add(fields[1]);
    }
  }
  expect(types).toEqual(new Set(['DUST', 'ENCHANT', 'FLAME']));
  view.clearParticles();
});

test('invalid inputs fail before generating a partial or unsafe download', () => {
  for (const id of ['../bad', 'a/b', '', 'a'.repeat(245)]) {
    expect(() => particleBundle(id, {}, 5, [dust()])).toThrow(
      ParticlePackError
    );
  }
  for (const interval of [0, 1.5, 41, NaN]) {
    expect(() => particleBundle('gate', {}, interval, [dust()])).toThrow(
      ParticlePackError
    );
  }
  const invalid = dust();
  invalid.particle.type = 'FLAME\nplay CRIT';
  const huge = dust();
  huge.points = Array.from({ length: 65537 }, () => huge.points[0]);
  const badPosition = dust();
  badPosition.points[0].x = Infinity;
  for (const frame of [[], [invalid], [huge], [badPosition]]) {
    expect(() => particleBundle('gate', {}, 5, frame)).toThrow(
      ParticlePackError
    );
  }
  for (const data of [
    { Addon: 'value' },
    { 'Addon.Particles': 'stars' },
    { 'Addon.Particles': [1] },
  ]) {
    expect(() => particleBundle('gate', data, 5, [dust()])).toThrow(
      ParticlePackError
    );
  }
});

test('each selectable particle exports its server name without losing the stored dust settings', async () => {
  const layer = dust();
  const original = structuredClone(layer.particle);
  expect(serverParticleType('ENCHANTMENT_TABLE')).toBe('ENCHANT');
  expect(serverParticleType('REDSTONE')).toBe('DUST');
  expect(serverParticleType('unknown')).toBeUndefined();
  for (const type of particleTypes) {
    layer.particle.type = type;
    const { file } = particleBundle('gate', {}, 4, [layer]);
    const files = await unpack(file);
    const pack = files['ParticlePacks/gate-particles.yml'] as {
      portal: { play: string[] };
    };
    expect(pack.portal.play).toEqual([
      'playLocal ' +
        type +
        ' 1.25 -0.666667 0 1 0 0 0' +
        (type === 'DUST' ? ' DustOptions(Color(255,30,0),1.5)' : ''),
    ]);
    expect(layer.particle).toEqual({ ...original, type });
  }
});
