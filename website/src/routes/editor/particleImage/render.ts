import { encode } from 'fast-png';

const size = 64;

// A shared alpha mask keeps the preview independent of external image files.
const mask = new Uint8Array(size * size);
for (const [x, y, radius] of [
  [32, 32, 8],
  [16, 12, 4],
  [47, 17, 3],
  [51, 42, 5],
  [12, 39, 3],
  [24, 52, 4],
  [39, 54, 2],
]) {
  for (let dy = -radius; dy < radius; dy++) {
    for (let dx = -radius; dx < radius; dx++) {
      const edge = Math.max(Math.abs(dx + 0.5), Math.abs(dy + 0.5));
      mask[(y + dy) * size + x + dx] = edge > radius - 1 ? 140 : 255;
    }
  }
}

export function particleImage(color: string | null) {
  const rgb = new Uint8ClampedArray([255, 255, 255]);
  if (color) {
    const parts = color.split(',', 3);
    for (const [i, channel] of parts.entries()) rgb[i] = parseInt(channel, 10);
  }
  const data = new Uint8Array(size * size * 4);
  for (let i = 0; i < mask.length; i++) {
    if (!mask[i]) continue;
    data.set(rgb, i * 4);
    data[i * 4 + 3] = mask[i];
  }
  return encode({ width: size, height: size, data });
}
