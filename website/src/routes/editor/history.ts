import type { EditorDesign } from './project';

type Design = Omit<EditorDesign, 'addons' | 'fileBase'>;

export interface EditorState extends EditorDesign {
  selectedParticleLayerId: string | null;
}

interface Snapshot {
  fileBase: string | null;
  design: string;
}

export function createHistory() {
  return {
    past: [] as Snapshot[],
    present: null as Snapshot | null,
    future: [] as Snapshot[],
  };
}

export type History = ReturnType<typeof createHistory>;

// Capture only editable values. Serializing here also tracks nested Qwik changes
// and keeps history independent from live layer objects.
export function snapshot(store: EditorState): Snapshot {
  // The imported file is already immutable JSON. Reuse that string across
  // edits instead of escaping and copying up to 1 MiB into each undo step.
  return {
    fileBase: store.fileBase ?? null,
    design: JSON.stringify({
      portalID: store.portalID,
      portalEnabled: store.portalEnabled,
      orientation: store.orientation,
      permission: store.permission,
      daylight: store.daylight,
      weather: store.weather,
      generator: store.generator,
      messageOnUse: store.messageOnUse,
      lightLevel: store.lightLevel,
      frameBlock: store.frameBlock,
      portalBlock: store.portalBlock,
      lighterBlock: store.lighterBlock,
      width: store.width,
      height: store.height,
      maxWidth: store.maxWidth,
      maxHeight: store.maxHeight,
      targetWorld: store.targetWorld,
      allowedWorlds: store.allowedWorlds,
      teleportDelay: store.teleportDelay,
      entityTravel: store.entityTravel,
      enableParticles: store.enableParticles,
      exitPortalEnable: store.exitPortalEnable,
      exitWidth: store.exitWidth,
      exitHeight: store.exitHeight,
      particleLayers: store.particleLayers,
      particleFreq: store.particleFreq,
      enabledAddons: store.addons.filter((a) => a.enabled).map((a) => a.name),
    }),
  };
}

export function sameSnapshot(left: Snapshot | null, right: Snapshot) {
  return left?.fileBase === right.fileBase && left.design === right.design;
}

export function record(history: History, next: Snapshot) {
  if (sameSnapshot(history.present, next)) return;
  if (history.present) history.past.push(history.present);
  if (history.past.length > 50) history.past.shift();
  history.present = next;
  history.future.length = 0;
}

export function step(
  history: History,
  store: EditorState,
  direction: 'undo' | 'redo'
) {
  // Include edits made in the same turn before the tracking task runs.
  record(history, snapshot(store));
  const undo = direction === 'undo';
  const next = (undo ? history.past : history.future).pop();
  if (!next || !history.present) return;
  (undo ? history.future : history.past).push(history.present);
  history.present = next;

  const { enabledAddons, ...design } = JSON.parse(next.design) as Design & {
    enabledAddons: string[];
  };
  Object.assign(store, design, { fileBase: next.fileBase });
  for (const addon of store.addons)
    addon.enabled = enabledAddons.includes(addon.name);
  if (
    !store.particleLayers.some(
      (layer) => layer.id === store.selectedParticleLayerId
    )
  ) {
    store.selectedParticleLayerId = store.particleLayers[0]?.id ?? null;
  }
}

export function shortcut(event: KeyboardEvent) {
  if (
    event.defaultPrevented ||
    event.isComposing ||
    event.altKey ||
    !(event.ctrlKey || event.metaKey)
  )
    return;
  const target = event.target as HTMLElement | null;
  if (target?.isContentEditable || target?.closest?.('input, textarea, select'))
    return;
  const key = event.key.toLowerCase();
  if (key === 'z') return event.shiftKey ? 'redo' : 'undo';
  if (key === 'y' && !event.shiftKey) return 'redo';
}
