import { expect, test } from 'vite-plus/test';
import { editorNumber } from './numericInput';

test('numeric editing allows intermediate digits without storing invalid dimensions', () => {
  const size = { min: 2, max: 20 };
  expect(editorNumber(1, size, false)).toBeUndefined();
  expect(editorNumber(12, size, false)).toBe(12);
  expect(editorNumber(1, size, true)).toBe(2);
  expect(editorNumber(99, size, true)).toBe(20);
  expect(editorNumber(3.8, size, true)).toBe(4);
  for (const invalid of [NaN, Infinity, -Infinity])
    expect(editorNumber(invalid, size, true)).toBeUndefined();
});

test('whole tick and count values stay distinct from fractional particle settings', () => {
  const ticks = { min: 1, max: 40 };
  expect(editorNumber(99, ticks, false)).toBeUndefined();
  expect(editorNumber(99, ticks, true)).toBe(40);
  expect(editorNumber(2.25, ticks, false)).toBeUndefined();
  expect(editorNumber(2.25, ticks, true)).toBe(2);
  expect(editorNumber(0, { min: 0, max: 30 }, false)).toBe(0);
  expect(editorNumber(0.05, { min: 0, max: 0.5, step: 0.01 }, true)).toBe(0.05);
  expect(editorNumber(0, { min: 0.1, max: 5, step: 0.1 }, true)).toBe(0.1);
});
