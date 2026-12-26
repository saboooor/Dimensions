import { expect, test } from 'vite-plus/test';
import { dump, load } from 'js-yaml';
import { Settings } from '../routes/editor/lib/settings';
import { expandPortalSettings } from './portalSettings';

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
  expect(load(dump(expanded))).toEqual({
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
