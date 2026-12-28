import type { EditorDesign } from './project';

type Design = Omit<EditorDesign, 'addons'>;

export interface EditorState extends EditorDesign {
  selectedParticleLayerId: string | null;
}

export function createHistory() {
  return { past: [] as string[], present: '', future: [] as string[] };
}

export type History = ReturnType<typeof createHistory>;

// Capture only editable values. Serializing here also tracks nested Qwik changes
// and keeps history independent from live layer objects.
export function snapshot(store: EditorState) {
  return JSON.stringify({
    portalID: store.portalID,
    portalEnabled: store.portalEnabled,
    orientation: store.orientation,
    permission: store.permission,
    messageOnUse: store.messageOnUse,
    lightLevel: store.lightLevel,
    fileBase: store.fileBase ?? null,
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
    enableParticles: store.enableParticles,
    exitPortalEnable: store.exitPortalEnable,
    exitWidth: store.exitWidth,
    exitHeight: store.exitHeight,
    particleLayers: store.particleLayers,
    particleFreq: store.particleFreq,
    enabledAddons: store.addons.filter((a) => a.enabled).map((a) => a.name),
  });
}

export function record(history: History, next: string) {
  if (next === history.present) return;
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
  if (!next) return;
  (undo ? history.future : history.past).push(history.present);
  history.present = next;

  const { enabledAddons, ...design } = JSON.parse(next) as Design & {
    enabledAddons: string[];
  };
  Object.assign(store, design);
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
