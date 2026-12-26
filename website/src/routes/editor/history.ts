import type { LayerData } from './lib/types';

interface Design {
  portalID: string;
  frameBlock: string;
  portalBlock: string;
  lighterBlock: string;
  width: number;
  height: number;
  targetWorld: string;
  teleportDelay: number;
  enableParticles: boolean;
  exitPortalEnable: boolean;
  particleLayers: LayerData[];
  particleFreq: number;
}

interface EditorState extends Design {
  addons: { name: string; enabled: boolean }[];
  selectedParticleLayerId: string | null;
}

export function createHistory() {
  return { past: [] as string[], present: '', future: [] as string[] };
}

type History = ReturnType<typeof createHistory>;

// Capture only editable values. Serializing here also tracks nested Qwik changes
// and keeps history independent from live layer objects.
export function snapshot(store: EditorState) {
  return JSON.stringify({
    portalID: store.portalID,
    frameBlock: store.frameBlock,
    portalBlock: store.portalBlock,
    lighterBlock: store.lighterBlock,
    width: store.width,
    height: store.height,
    targetWorld: store.targetWorld,
    teleportDelay: store.teleportDelay,
    enableParticles: store.enableParticles,
    exitPortalEnable: store.exitPortalEnable,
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
