import { decode } from 'fast-png';
import { expect, test } from 'vite-plus/test';
import { particleImage } from './render';

test('the preview is a transparent PNG in the requested color', () => {
  const { data, width, height, channels } = decode(
    particleImage('0, 128, 255')
  );
  expect([width, height, channels]).toEqual([64, 64, 4]);
  const pixels = new Set<string>();
  for (let i = 0; i < data.length; i += 4)
    pixels.add(data.slice(i, i + 4).join(','));
  expect(pixels).toEqual(
    new Set(['0,0,0,0', '0,128,255,140', '0,128,255,255'])
  );
});

test('clamps channels and preserves defaults without leaking colors between requests', () => {
  const center = (color: string | null) => {
    const { data, width } = decode(particleImage(color));
    const offset = (32 * width + 32) * 4;
    return Array.from(data.slice(offset, offset + 4));
  };
  expect(center(null)).toEqual([255, 255, 255, 255]);
  expect(center('7')).toEqual([7, 255, 255, 255]);
  expect(center('-1,not-a-number,300,extra')).toEqual([0, 0, 255, 255]);
  expect(center('0,0,0')).toEqual([0, 0, 0, 255]);
  expect(center('')).toEqual([255, 255, 255, 255]);
});
