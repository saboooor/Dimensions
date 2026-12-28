import type { LayerData } from './lib/types';
import { Utils } from './lib/utils';

// Presets are reusable templates. Each editable instance needs its own ID
// and its own nested color, position, animation and shape settings.
export function instantiateLayer(template: LayerData) {
  return { ...Utils.deepClone(template), id: Utils.generateId() };
}

export function duplicateLayer(layers: LayerData[], id: string) {
  const index = layers.findIndex((layer) => layer.id === id);
  if (index < 0) return;
  const copy = instantiateLayer(layers[index]);
  copy.name += ' copy';
  layers.splice(index + 1, 0, copy);
  return copy.id;
}

export const particleTypes = ['DUST', 'FLAME', 'ENCHANT'] as const;

// Older presets use the pre-1.21 names. Preserve them until the user chooses a type.
export function serverParticleType(type: string) {
  if (type === 'REDSTONE') return 'DUST';
  if (type === 'ENCHANTMENT_TABLE') return 'ENCHANT';
  return particleTypes.find((name) => name === type);
}
