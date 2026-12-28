import { convertIndexedToRgb, decode, encode } from 'fast-png';
import blocks from '../../../lib/blocks.json';

const icons = new Map(blocks.map(({ key, icon }) => [key, icon]));
const tile = 60;
const width = tile * 4;
const height = tile * 5;
type ReadAsset = (path: string) => Promise<Response>;

function textureName(value: string | undefined, fallback: string) {
  const name = value
    ?.trim()
    .toLowerCase()
    .replace(/^minecraft:/, '');
  return name && /^[a-z0-9_]+$/.test(name) ? name : fallback;
}

// The texture set includes indexed, grayscale, RGB and RGBA files. Normalize
// only the first frame of vertical animation strips before scaling a tile.
export function firstFrame(bytes: ArrayBuffer) {
  const image = decode(bytes);
  const { width, depth } = image;
  const height =
    image.height > width && image.height % width === 0 ? width : image.height;
  if (!image.palette && depth < 8) {
    const max = (1 << depth) - 1;
    image.palette = Array.from({ length: max + 1 }, (_, i) => {
      const value = Math.round((255 * i) / max);
      return [value, value, value, image.transparency?.[0] === i ? 0 : 255];
    });
  }
  const data = image.palette ? convertIndexedToRgb(image) : image.data;
  const channels = image.palette?.[0].length ?? image.channels;
  const rgba = new Uint8ClampedArray(width * height * 4);
  const scale = depth === 16 ? 1 / 257 : 1;
  const transparent = image.palette ? undefined : image.transparency;
  for (let i = 0, j = 0; i < rgba.length; i += 4, j += channels) {
    rgba[i] = data[j] * scale;
    rgba[i + 1] = channels < 3 ? rgba[i] : data[j + 1] * scale;
    rgba[i + 2] = channels < 3 ? rgba[i] : data[j + 2] * scale;
    rgba[i + 3] = channels % 2 === 0 ? data[j + channels - 1] * scale : 255;
    if (transparent?.every((value, k) => value === data[j + k]))
      rgba[i + 3] = 0;
  }
  return { width, height, rgba };
}

async function texture(
  read: ReadAsset,
  folder: string,
  input: string | undefined,
  fallback: string
) {
  const name = textureName(input, fallback);
  const icon = folder === 'items' ? name : (icons.get(name) ?? name);
  const fetchTexture = async (key: string) => {
    const response = await read(
      '/editor/Images/' + folder + '/' + key + '.png'
    );
    if (!response.ok) throw new Error('Missing texture ' + key);
    return firstFrame(await response.arrayBuffer());
  };
  try {
    return await fetchTexture(icon);
  } catch (error) {
    if (icon === fallback) throw error;
    return fetchTexture(fallback);
  }
}

export async function renderPortal(images: string, read: ReadAsset) {
  const [frame, inside, item] = images.split(',', 3);
  const [border, portal, lighter] = await Promise.all([
    texture(read, 'blocks', frame, 'stone'),
    texture(read, 'frames', inside, 'nether_portal'),
    texture(read, 'items', item, 'flint_and_steel'),
  ]);
  const data = new Uint8ClampedArray(width * height * 4);
  function draw(
    image: ReturnType<typeof firstFrame>,
    col: number,
    row: number,
    opacity = 1
  ) {
    for (let y = 0; y < tile; y++) {
      const fromY = Math.floor((y * image.height) / tile) * image.width;
      const toY = (row * tile + y) * width + col * tile;
      for (let x = 0; x < tile; x++) {
        const from = (fromY + Math.floor((x * image.width) / tile)) * 4;
        const to = (toY + x) * 4;
        const alpha = (image.rgba[from + 3] * opacity) / 255;
        for (let c = 0; c < 3; c++) {
          data[to + c] =
            image.rgba[from + c] * alpha + data[to + c] * (1 - alpha);
        }
        data[to + 3] = 255;
      }
    }
  }
  for (let row = 0; row < 5; row++) {
    for (let col = 0; col < 4; col++) {
      const edge = row === 0 || row === 4 || col === 0 || col === 3;
      if (edge) draw(border, col, row);
      else draw(portal, col, row, 0.65);
    }
  }
  draw(lighter, 0, 4);
  return encode({ width, height, data });
}
