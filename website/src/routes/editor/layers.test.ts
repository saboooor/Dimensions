import { expect, test } from 'vite-plus/test';
import { Presets } from './lib/presets';
import { duplicateLayer, instantiateLayer } from './layers';

test('every preset yields independent, selectable layer instances', () => {
  for (const preset of Object.values(Presets.definitions)) {
    const first = preset.layers.map(instantiateLayer);
    const second = preset.layers.map(instantiateLayer);
    const ids = [...first, ...second].map((layer) => layer.id);
    expect(ids.every(Boolean)).toBe(true);
    expect(new Set(ids).size).toBe(ids.length);
    first.forEach((layer, index) => {
      expect(layer.particle.color).not.toBe(
        preset.layers[index].particle.color
      );
      expect(layer.shape.params).not.toBe(second[index].shape.params);
    });
  }
});

test('duplicating a strand preserves the other strand and copies settings by value', () => {
  const layers =
    Presets.definitions['Red-Blue Helix'].layers.map(instantiateLayer);
  const [red, blue] = layers;
  red.enabled = false;
  const id = duplicateLayer(layers, red.id);
  expect(id).toBeTruthy();
  expect(id).not.toBe(red.id);
  const copy = layers[1];
  expect(copy).toEqual({ ...red, id, name: 'Red Strand copy' });
  copy.particle.color.r = 0;
  copy.shape.params.radius = 9;
  copy.position.x = 4;
  copy.animation.float = true;
  copy.enabled = true;
  expect(red.particle.color.r).toBe(255);
  expect(red.shape.params.radius).toBe(1);
  expect(red.position.x).toBe(0);
  expect(red.animation.float).toBe(false);
  expect(red.enabled).toBe(false);
  expect(layers.filter((layer) => layer.id !== id)).toEqual([red, blue]);
  expect(duplicateLayer(layers, 'deleted')).toBeUndefined();
  expect(layers).toHaveLength(3);
});
