import { dump, YAML11_SCHEMA } from 'js-yaml';

export const YamlConverter = {
  convert(input: unknown): string {
    const config: unknown =
      typeof input === 'string' ? JSON.parse(input) : input;
    // Bukkit reads YAML 1.1, where unquoted names like "on" can become booleans.
    return dump(config, { schema: YAML11_SCHEMA, noRefs: true });
  },
};
