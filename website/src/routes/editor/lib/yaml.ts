import { dumpBukkitYaml } from '../../../util/portalSettings';

export const YamlConverter = {
  convert(input: unknown): string {
    const config: unknown =
      typeof input === 'string' ? JSON.parse(input) : input;
    return dumpBukkitYaml(config);
  },
};
