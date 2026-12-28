import { expect } from 'vite-plus/test';
import { eq } from 'drizzle-orm';
import { users, userPortals } from '../../util/db';
import { test } from '../../util/testing/database';
import { buildProject, initialDesign, validPortalName } from './project';
import { loadPortal, parseProject, parsePortalId, savePortal } from './storage';
import { Settings } from './lib/settings';

function form(name: string, project: unknown, original?: string) {
  const body = new FormData();
  body.set('portalID', name);
  body.set('savePortal', JSON.stringify(project));
  if (original) body.set('original', original);
  return body;
}

const legacy = {
  portalID: 'gate',
  data: {
    DisplayName: 'Friendly name',
    'Portal.Frame.Material': 'QUARTZ_BLOCK',
    'Portal.MinimumWidth': 5,
    'Portal.MaximumWidth': 16,
    'Options.AllowedWorlds': ['world'],
    'Options.TeleportDelay': 0,
    'Options.EnableParticles': false,
    'Options.ExitPortal.Enable': false,
    'Addon.Custom.Key': 'retained',
  },
  addons: ['Custom', 'Weather'],
};

test('old saves reopen with the same settings, including false and zero', () => {
  const saved = parseProject(
    Settings.toSaveString('gate', legacy.data, legacy.addons)
  );
  expect(saved).not.toBeNull();
  const design = initialDesign(saved, 'gate');
  expect(design).toMatchObject({
    width: 5,
    frameBlock: 'QUARTZ_BLOCK',
    teleportDelay: 0,
    enableParticles: false,
    exitPortalEnable: false,
  });
  const updated = buildProject(
    {
      ...design,
      targetWorld: 'destination',
      portalID: 'new_name',
      addons: [
        { name: 'Weather', enabled: false },
        { name: 'Biomes', enabled: true },
      ],
      particleLayers: [],
      particleFreq: 12,
    },
    saved
  );
  expect(updated.data).toMatchObject({
    ...legacy.data,
    'World.Name': 'destination',
  });
  expect(updated.addons).toEqual(['Biomes', 'Custom']);
  expect(parseProject(JSON.stringify(updated))).toMatchObject({
    portalID: 'new_name',
    particleLayers: [],
    particleFreq: 12,
  });
});

test('portals default to enabled and the switch overrides previous server settings', () => {
  const saved = parseProject(JSON.stringify({ data: { Enable: false } }));
  expect(initialDesign(null, '').portalEnabled).toBe(true);
  expect(initialDesign(legacy, 'gate').portalEnabled).toBe(true);
  const design = {
    ...initialDesign(saved, 'disabled'),
    addons: [],
    particleLayers: [],
    particleFreq: 20,
  };
  expect(design.portalEnabled).toBe(false);
  expect(Settings.toYaml(buildProject(design, saved).data)).toContain(
    'Enable: false'
  );
  design.portalEnabled = true;
  expect(buildProject(design, saved).data.Enable).toBe(true);
});

test('saves are private, and updates keep visibility, likes and an existing thumbnail', async ({
  db,
}) => {
  const body = form('gate', legacy);
  body.set('portalIMG', 'data:image/png;base64,AAA');
  expect(await savePortal(db, 'author', 0, body)).toBe(1);
  expect(await loadPortal(db, 1)).toBeUndefined();
  const old = await loadPortal(db, 1, 'author');
  expect(old?.public).toBe(0);
  await db
    .update(userPortals)
    .set({ public: 1, liked: '["1"]' })
    .where(eq(userPortals.id, 1));
  const update = form('renamed', legacy, old?.data);
  expect(await savePortal(db, 'author', 1, update)).toBe(1);
  expect(await savePortal(db, 'author', 1, update)).toBeNull();
  const rows = await db.select().from(userPortals);
  expect(rows).toHaveLength(1);
  expect(rows[0]).toMatchObject({
    maker: 'author',
    portalID: 'renamed',
    public: 1,
    liked: '["1"]',
    img: 'data:image/png;base64,AAA',
  });
  expect(parseProject(rows[0].data)?.portalID).toBe('renamed');
});

test('only visible designs can be copied and copies are independent', async ({
  db,
}) => {
  await db.insert(users).values({ id: 'admin', rank: 'Admin' });
  await savePortal(db, 'author', 0, form('gate', legacy));
  expect(await loadPortal(db, 1, 'other')).toBeUndefined();
  expect(await loadPortal(db, 1, 'admin')).toMatchObject({ maker: 'author' });
  expect(await savePortal(db, 'other', 1, form('copy', legacy))).toBeNull();
  await db
    .update(userPortals)
    .set({ public: 1, liked: '["1"]' })
    .where(eq(userPortals.id, 1));
  expect(await loadPortal(db, 1)).toMatchObject({ maker: 'author' });
  expect(await savePortal(db, 'other', 1, form('copy', legacy))).toBe(2);
  const rows = await db.select().from(userPortals).orderBy(userPortals.id);
  expect(rows[0]).toMatchObject({
    maker: 'author',
    public: 1,
    portalID: 'gate',
  });
  expect(rows[1]).toMatchObject({
    maker: 'other',
    public: 0,
    portalID: 'copy',
    liked: '[]',
  });
});

test('malformed or missing originals never get silently replaced', async ({
  db,
}) => {
  await db
    .insert(userPortals)
    .values({ maker: 'owner', portalID: 'gate', img: '', data: 'bad data' });
  for (const id of [1, 2])
    expect(await savePortal(db, 'owner', id, form('new', legacy))).toBeNull();
  expect(await savePortal(db, 'owner', 0, form('bad/name', legacy))).toBeNull();
  expect(
    await savePortal(db, 'owner', 0, form('bad', { data: [] }))
  ).toBeNull();
  const rows = await db.select().from(userPortals);
  expect(rows).toHaveLength(1);
  expect(rows[0].data).toBe('bad data');
});

test('validate URL IDs, renderer inputs and portable filenames', () => {
  expect(parsePortalId(null)).toBe(0);
  expect(parsePortalId('21')).toBe(21);
  for (const raw of ['-1', '3foo', '1.2', '9007199254740993', ''])
    expect(parsePortalId(raw)).toBeNull();
  for (const name of [
    '.',
    '..',
    '.hidden',
    '海'.repeat(84),
    'bad/name',
    'two words',
    '🧱',
    'a'.repeat(252),
  ])
    expect(validPortalName(name)).toBe(false);
  expect(validPortalName('Forêt_3')).toBe(true);
  expect(validPortalName('gate.3')).toBe(true);
  expect(validPortalName('海'.repeat(83) + 'ab')).toBe(true);
  for (const data of [
    { 'Portal.MinimumWidth': 50000 },
    { 'Portal.InsideMaterial': {} },
    { 'World.Name': 1 },
    { '__proto__.k': true },
  ]) {
    expect(parseProject(JSON.stringify({ data }))).toBeNull();
  }
  expect(
    parseProject(JSON.stringify({ data: {}, particleLayers: [{}] }))
  ).toBeNull();
});

test('nested server settings reopen for editing and preserve unrelated fields', () => {
  const data = {
    Portal: {
      Frame: { Material: 'GLOWSTONE', Face: 'side' },
      MinimumWidth: 6,
      MaximumWidth: 30,
      InsideSprite: '<sprite:example:rain>',
    },
    Options: {
      EnableParticles: false,
      TeleportDelay: 0,
      ExitPortal: { Enable: false, FixedWidth: 7 },
    },
    Entities: { Spawning: { List: ['SHEEP;3'], Delay: '5s' } },
    World: { Name: 'sky' },
    Addon: { 'custom.v2': { 'raw.key': false }, Named: ['one', 'two'] },
  };
  const saved = parseProject(JSON.stringify({ data }));
  const design = initialDesign(saved, 'gate');
  expect(design).toMatchObject({
    frameBlock: 'GLOWSTONE',
    width: 6,
    enableParticles: false,
    teleportDelay: 0,
    exitPortalEnable: false,
    targetWorld: 'sky',
  });
  const updated = buildProject(
    {
      ...design,
      frameBlock: 'STONE',
      targetWorld: 'other',
      addons: [],
      particleLayers: [],
      particleFreq: 20,
    },
    saved
  );
  expect(Settings.toNested(updated.data)).toMatchObject({
    ...data,
    Portal: { ...data.Portal, Frame: { Material: 'STONE', Face: 'side' } },
    World: { Name: 'other' },
  });
});

test('explicit dotted edits win and invalid nested controls fail before rendering', () => {
  for (const data of [
    { Portal: { MinimumHeight: 10000 } },
    { Portal: { Frame: { Material: [] } } },
    { Options: { ExitPortal: { Enable: 'no' } } },
    { Addon: { Foo: { constructor: 'no' } } },
    { Portal: { Frame: 3 } },
  ])
    expect(parseProject(JSON.stringify({ data }))).toBeNull();
  const data = {
    'World.Name': 'new',
    World: { Name: 'old' },
    Options: { BuildExitPortal: false },
  };
  const design = initialDesign(parseProject(JSON.stringify({ data })), 'gate');
  expect(design.targetWorld).toBe('new');
  expect(design.exitPortalEnable).toBe(false);
});
