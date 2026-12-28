import { decode, encode } from 'fast-png';
import { expect, test } from 'vite-plus/test';
import { firstFrame, renderPortal } from './render';

function image(data: number[], channels = 4) {
  return new Uint8Array(
    encode({
      width: 1,
      height: data.length / channels,
      channels,
      data: new Uint8Array(data),
    })
  );
}

test('scales the first animation frame, blends the lighter and resolves material names once', async () => {
  const paths: string[] = [];
  const bytes = await renderPortal(
    ' MINECRAFT:OBSIDIAN ,nether_portal,flint_and_steel',
    (path) => {
      paths.push(path);
      const texture = path.includes('/items/')
        ? image([200, 0, 0, 128])
        : path.includes('/frames/')
          ? image([0, 200, 0, 255, 255, 0, 0, 255])
          : image([0, 0, 200], 3);
      return Promise.resolve(new Response(texture));
    }
  );
  expect(paths).toEqual([
    '/editor/Images/blocks/obsidian.png',
    '/editor/Images/frames/nether_portal.png',
    '/editor/Images/items/flint_and_steel.png',
  ]);
  const { width, height, data } = decode(bytes);
  const pixel = (x: number, y: number) =>
    Array.from(data.slice((y * width + x) * 4, (y * width + x + 1) * 4));
  expect([width, height]).toEqual([240, 300]);
  expect(pixel(59, 59)).toEqual([0, 0, 200, 255]);
  expect(pixel(60, 60)).toEqual([0, 130, 0, 255]);
  expect(pixel(179, 239)).toEqual([0, 130, 0, 255]);
  expect(pixel(180, 240)).toEqual([0, 0, 200, 255]);
  expect(pixel(10, 280)).toEqual([100, 0, 100, 255]);
});

test('uses bundled defaults for unknown IDs, bad paths and corrupt images', async () => {
  const paths: string[] = [];
  await renderPortal('missing,../elsewhere?bad,broken', (path) => {
    paths.push(path);
    if (path.includes('missing'))
      return Promise.resolve(new Response(null, { status: 404 }));
    if (path.includes('broken'))
      return Promise.resolve(new Response('bad PNG'));
    return Promise.resolve(new Response(image([50, 128], 2)));
  });
  expect(paths.sort()).toEqual([
    '/editor/Images/blocks/missing.png',
    '/editor/Images/blocks/stone.png',
    '/editor/Images/frames/nether_portal.png',
    '/editor/Images/items/broken.png',
    '/editor/Images/items/flint_and_steel.png',
  ]);
  await expect(
    renderPortal('', () => Promise.resolve(new Response(null, { status: 404 })))
  ).rejects.toThrow('Missing texture');
});

test('keeps grayscale alpha and indexed colors', () => {
  expect(Array.from(firstFrame(image([45, 29], 2).buffer).rgba)).toEqual([
    45, 45, 45, 29,
  ]);
  const png = encode({
    width: 2,
    height: 1,
    channels: 1,
    data: new Uint8Array([0, 1]),
    palette: [
      [200, 15, 0, 0],
      [1, 2, 3, 255],
    ],
  });
  expect(Array.from(firstFrame(new Uint8Array(png).buffer).rgba)).toEqual([
    200, 15, 0, 0, 1, 2, 3, 255,
  ]);
});
