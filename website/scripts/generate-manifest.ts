import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import mcData from 'minecraft-data';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const projectRoot = path.resolve(__dirname, '..');

const fileOrder = new Intl.Collator('en');

function textures(blocksPath: string, itemsPath: string) {
  if (!fs.existsSync(blocksPath) || !fs.existsSync(itemsPath)) return null;
  const list = (dir: string) =>
    fs
      .readdirSync(dir)
      .filter((file) => file.endsWith('.png'))
      .sort((left, right) => fileOrder.compare(left, right));
  const blocks = list(blocksPath);
  const items = list(itemsPath);
  if (!blocks.length || !items.length) return null;
  return { blocksPath, itemsPath, blocks, items };
}

async function findTextures() {
  const local = path.join(
    projectRoot,
    'Minecraft-default-assets/assets/minecraft/textures'
  );
  const preferred = textures(
    path.join(local, 'block'),
    path.join(local, 'item')
  );
  if (preferred) return preferred;

  const { default: mcAssets } = await import('minecraft-assets');
  const checked = new Set<string>();
  for (const release of mcData.versions.pc) {
    if (release.releaseType !== 'release') continue;
    const assets = mcAssets(release.minecraftVersion);
    if (!assets || checked.has(assets.directory)) continue;
    checked.add(assets.directory);
    const files = textures(
      path.join(assets.directory, 'blocks'),
      path.join(assets.directory, 'items')
    );
    if (files) return files;
  }
  throw new Error(
    'No complete set of Minecraft block and item textures found.'
  );
}

const source = await findTextures();
const rawBlocks = source.blocks.map((file) => file.slice(0, -4));
const rawItems = source.items.map((file) => file.slice(0, -4));

function copyTextures(directory: string, files: string[], destination: string) {
  const output = path.join(projectRoot, 'public/editor/Images', destination);
  fs.mkdirSync(output, { recursive: true });
  for (const file of files)
    fs.copyFileSync(path.join(directory, file), path.join(output, file));
}

const texFiles = new Set(rawBlocks);

const getIconTexture = (name: string): string | null => {
  if (texFiles.has(name)) return name;
  const candidates = [
    name + '_side',
    name + '_front',
    name + '_top',
    name + '_block',
    name + '_bottom',
    name + '_0',
    name + '_stage0',
  ];
  for (const c of candidates) {
    if (texFiles.has(c)) return c;
  }
  return null;
};

const targetVersion =
  mcData.supportedVersions.pc.find((v) => v === '26.2') ||
  mcData.supportedVersions.pc[mcData.supportedVersions.pc.length - 1];

const mc = mcData(targetVersion);
const blocksRegistry = mc.blocksArray
  .filter((b) => b.name !== 'air')
  .map((b) => {
    const icon = getIconTexture(b.name);
    if (!icon) return null;
    return {
      id: `minecraft:${b.name}`,
      key: b.name,
      name: b.displayName || b.name,
      icon,
    };
  })
  .filter(Boolean);

// Keep the previous manifests if the registry or any copy fails.
if (!blocksRegistry.length)
  throw new Error('No Minecraft blocks matched the available textures.');
copyTextures(source.blocksPath, source.blocks, 'blocks');
copyTextures(source.blocksPath, source.blocks, 'frames');
copyTextures(source.itemsPath, source.items, 'items');

const manifest = {
  blocks: rawBlocks,
  frames: rawBlocks,
  items: rawItems,
};

const libManifestPath = path.join(projectRoot, 'src/lib/texture-manifest.json');
const libBlocksPath = path.join(projectRoot, 'src/lib/blocks.json');

fs.writeFileSync(libManifestPath, JSON.stringify(manifest, null, 2), 'utf8');
fs.writeFileSync(
  libBlocksPath,
  JSON.stringify(blocksRegistry, null, 2),
  'utf8'
);

console.log(
  `Generated ${blocksRegistry.length} blocks for Minecraft ${targetVersion} with ${rawBlocks.length} block and ${rawItems.length} item textures.`
);
