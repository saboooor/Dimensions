import { expect, test, vi } from 'vite-plus/test';
import {
  BufferAttribute,
  Group,
  type Points,
  type PointsMaterial,
} from 'three';
import type { LayerData } from './lib/types';
import { Viewport } from './lib/viewport';
import { validateProject } from './projectSchema';

function ring(): LayerData {
  return {
    name: 'ring',
    enabled: true,
    section: 'portal',
    particle: { type: 'REDSTONE', color: { r: 255, g: 0, b: 0 }, size: 1 },
    shape: { type: 'ring', params: { density: 12, radius: 2 } },
    position: { x: 1, y: 2, z: 3 },
    animation: { rotate: true, rotateSpeed: 1, float: false },
  };
}

test('animated layers reuse their Three.js resources across 120 frames', () => {
  const view = new Viewport();
  view.particleGroup = new Group();
  const layer = ring();
  view.updateParticles([layer], 0);
  const cloud = view.particleGroup.children[0] as Points;
  const geometry = cloud.geometry;
  const positions = geometry.getAttribute('position') as BufferAttribute;
  const material = cloud.material as PointsMaterial;
  const version = positions.version;
  expect(positions.getX(0)).toBe(3);
  geometry.computeBoundingSphere();
  layer.particle = {
    ...layer.particle,
    color: { r: 0, g: 255, b: 0 },
    size: 2,
  };
  for (let i = 1; i <= 120; i++)
    view.updateParticles([layer], (i * Math.PI) / 240);
  expect(view.particleGroup.children).toHaveLength(1);
  expect(view.particleGroup.children[0]).toBe(cloud);
  expect(cloud.material).toBe(material);
  expect(cloud.geometry).toBe(geometry);
  expect(geometry.getAttribute('position')).toBe(positions);
  expect(positions.version).toBe(version + 120);
  expect(positions.getX(0)).toBeCloseTo(1);
  expect(positions.getY(0)).toBeCloseTo(4);
  expect(positions.getZ(0)).toBe(3);
  expect(geometry.boundingSphere).toBeNull();
  expect(material.size).toBeCloseTo(0.24);
  expect(material.color.g).toBe(1);
  view.clearParticles();
});

test('changing density or disabling layers disposes only retired resources', () => {
  const view = new Viewport();
  view.particleGroup = new Group();
  const layers = [ring(), ring()];
  view.updateParticles(layers, 0);
  const [first, second] = view.particleGroup.children as Points[];
  const oldGeometry = vi.spyOn(first.geometry, 'dispose');
  const keptMaterial = vi.spyOn(first.material as PointsMaterial, 'dispose');
  const removedGeometry = vi.spyOn(second.geometry, 'dispose');
  const removedMaterial = vi.spyOn(
    second.material as PointsMaterial,
    'dispose'
  );

  layers[0].shape.params.density = 15;
  layers[1].enabled = false;
  view.updateParticles(layers, 1);
  expect(view.particleGroup.children).toHaveLength(1);
  expect(first.geometry.getAttribute('position').count).toBe(15);
  expect(oldGeometry).toHaveBeenCalledTimes(1);
  expect(keptMaterial).not.toHaveBeenCalled();
  expect(removedGeometry).toHaveBeenCalledTimes(1);
  expect(removedMaterial).toHaveBeenCalledTimes(1);
  view.updateParticles([], 2);
  view.clearParticles();
  expect(keptMaterial).toHaveBeenCalledTimes(1);
  expect(view.particleGroup.children).toHaveLength(0);
});

test('zero speed stays still and zero border offset produces exact edges', () => {
  const view = new Viewport();
  const layer = ring();
  layer.animation.rotateSpeed = 0;
  for (const type of ['ring', 'spiral', 'helix', 'vortex', 'rain']) {
    layer.shape = { type, params: { speed: 0 } };
    expect(view._calcParticlePoints(layer, 4, 5, 1)).toEqual(
      view._calcParticlePoints(layer, 4, 5, 0)
    );
  }
  layer.shape = { type: 'border', params: { offsetRange: 0 } };
  const points = view._calcParticlePoints(layer, 4, 5, 1);
  expect(points).toHaveLength(45);
  for (const { x, y, z } of points) {
    expect(Math.abs(x) === 2 || Math.abs(y) === 2.5).toBe(true);
    expect(z).toBe(0);
  }
});

test('live particle counts are bounded even before a design is saved', () => {
  const view = new Viewport();
  const layer = ring();
  for (const type of [
    'ring',
    'spiral',
    'helix',
    'vortex',
    'rain',
    'random',
    'custom',
  ]) {
    layer.shape = { type, params: { density: 120, count: 120 } };
    expect(view._calcParticlePoints(layer, 4, 5, 0)).toHaveLength(100);
  }
});

test('account saves and local projects reject inherited shape and control names', () => {
  const layer = ring();
  const design = { data: {}, particleLayers: [layer] };
  expect(validateProject(design)).not.toBeNull();
  layer.shape.type = 'constructor';
  expect(validateProject(design)).toBeNull();
  layer.shape = { type: 'ring', params: { toString: 2 } };
  expect(validateProject(design)).toBeNull();
});
