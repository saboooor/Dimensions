import { load, YAML11_SCHEMA } from 'js-yaml';
import { expect, test } from 'vite-plus/test';
import { YamlConverter } from './yaml';

const portal = {
  configVersion: '4.0.0',
  Enable: true,
  DisplayName: "The End: player's gate",
  Portal: { Frame: { Material: 'OBSIDIAN' }, MinimumWidth: 4 },
  Options: { AllowedWorlds: [], ExitPortal: { Enable: false } },
  World: { Name: '001' },
  Entities: { Spawning: { List: ['ZOMBIE;30', 'SKELETON;30'] } },
};

test('exported YAML preserves nested portal settings from objects and JSON', () => {
  for (const input of [portal, JSON.stringify(portal)]) {
    const yaml = YamlConverter.convert(input);
    expect(load(yaml, { schema: YAML11_SCHEMA })).toEqual(portal);
  }
});

test('YAML 1.1 scalars stay strings and lists can contain mappings', () => {
  const values = {
    worlds: ['yes', 'off', 'null', '01', 'true', '2026-01-01'],
    actions: [{ command: 'say hello\nsay goodbye', args: {} }],
  };
  const yaml = YamlConverter.convert(values);
  expect(load(yaml, { schema: YAML11_SCHEMA })).toEqual(values);
});
