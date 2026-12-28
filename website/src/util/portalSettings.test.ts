import { expect, test } from 'vite-plus/test';
import { load, YAML11_SCHEMA } from 'js-yaml';
import { Settings } from '../routes/editor/lib/settings';
import { expandPortalSettings, preparePortalDownload } from './portalSettings';

test('the editor and download API expand the same saved data', () => {
  const data = {
    Enable: false,
    'Portal.Frame.Material': 'OBSIDIAN',
    'Portal.Frame.Face': 'all',
    'Options.TeleportDelay': 0,
    'Options.AllowedWorlds': ['overworld', 'end'],
    'Entities.Transformation': [],
    'Addon.Unset': 'skip',
    'Addon.Absent': undefined,
  };
  const expanded = expandPortalSettings(data);
  const download = preparePortalDownload(JSON.stringify({ data }));
  expect(download?.block).toBe('OBSIDIAN');
  expect(download?.yml).toBe(Settings.toYaml(data));
  expect(load(download!.yml, { schema: YAML11_SCHEMA })).toEqual({
    Enable: false,
    Portal: { Frame: { Material: 'OBSIDIAN', Face: 'all' } },
    Options: { TeleportDelay: 0, AllowedWorlds: ['overworld', 'end'] },
    Entities: { Transformation: [] },
  });
  expect(Settings.toNested(data)).toEqual(expanded);
});

test('overlapping sections do not mutate the saved input', () => {
  const portal = { Frame: { Face: 'all' } };
  const expanded = expandPortalSettings({
    Portal: portal,
    'Portal.Frame.Material': 'STONE',
    Options: false,
    'Options.EnableParticles': true,
  });
  expect(expanded).toEqual({
    Portal: { Frame: { Face: 'all', Material: 'STONE' } },
    Options: { EnableParticles: true },
  });
  expect(portal).toEqual({ Frame: { Face: 'all' } });
});

test('reserved paths are ignored without losing unrelated settings', () => {
  expect(
    expandPortalSettings({
      '__proto__.frame': 'ignored',
      'Addon.constructor.prototype': true,
      'Addon.Valid': true,
    })
  ).toEqual({ Addon: { Valid: true } });
});

test('legacy nested frames use the right icon and keep settings outside editor controls', () => {
  const data = {
    Portal: { Frame: { Material: 'GOLD_BLOCK' }, MinimumWidth: 45 },
    'World.Name': 'on',
    'Addon.Text': ['yes', '001', '03:04'],
  };
  const download = preparePortalDownload(JSON.stringify({ data }));
  expect(download).toEqual({ block: 'GOLD_BLOCK', yml: Settings.toYaml(data) });
  expect(load(download!.yml, { schema: YAML11_SCHEMA })).toEqual({
    Portal: data.Portal,
    World: { Name: 'on' },
    Addon: { Text: data['Addon.Text'] },
  });
  expect(preparePortalDownload('{"data":{"Enable":false}}')?.block).toBe(
    'STONE'
  );
});

test('unreadable and empty downloads are omitted individually', () => {
  for (const input of [
    'broken',
    'null',
    '{}',
    '{"data":{}}',
    '{"data":1}',
    '{"data":"oops"}',
    '{"data":[]}',
    '{"data":{"Addon.Option":"skip"}}',
  ]) {
    expect(preparePortalDownload(input)).toBeNull();
  }
});

test('reactive settings support overlapping add-on objects in either order', () => {
  const nested = { World: { Name: 'old', Spawn: [2, 4] } };
  const addon = new Proxy(nested, {});
  const additions = { 'Addon.World.Name': 'new' };
  for (const data of [
    { ...additions, Addon: addon },
    { Addon: addon, ...additions },
  ]) {
    expect(expandPortalSettings(data)).toEqual({
      Addon: { World: { Name: 'new', Spawn: [2, 4] } },
    });
    expect(nested.World.Name).toBe('old');
  }
});
