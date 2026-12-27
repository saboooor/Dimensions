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
