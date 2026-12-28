import { afterEach, expect, test, vi } from 'vite-plus/test';
import type { InstancedMesh, Material } from 'three';
import { Viewport } from './lib/viewport';

vi.mock('three', async (importOriginal) => ({
  ...(await importOriginal<typeof import('three')>()),
  WebGLRenderer: class {
    setPixelRatio = vi.fn();
    setSize = vi.fn();
    render = vi.fn();
    dispose = vi.fn();
  },
}));

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

function setup() {
  const pending: { onload?: () => void; onerror?: () => void }[] = [];
  const canvas = Object.assign(new EventTarget(), {
    parentElement: { clientWidth: 800, clientHeight: 500 },
  }) as unknown as HTMLCanvasElement;
  vi.stubGlobal(
    'window',
    Object.assign(new EventTarget(), { devicePixelRatio: 1 })
  );
  vi.stubGlobal(
    'ResizeObserver',
    class {
      observe = vi.fn();
      disconnect = vi.fn();
    }
  );
  vi.stubGlobal(
    'Image',
    class {
      set src(_url: string) {
        pending.push(this);
      }
      onload?: () => void;
      onerror?: () => void;
    }
  );
  vi.stubGlobal(
    'requestAnimationFrame',
    vi.fn(() => 0)
  );
  vi.stubGlobal('cancelAnimationFrame', vi.fn());
  const view = new Viewport(canvas);
  return { view, canvas, pending };
}

test('one rebuild per design change reuses the camera, textures and animation loop', () => {
  const { view, pending } = setup();
  const build = vi.spyOn(view, '_buildPortal');
  view.setPortal('OBSIDIAN', 'NETHER_PORTAL', 4, 5);
  view.start();
  view.cameraDistance = 18;
  view.setMaterials('obsidian', 'nether_portal');
  view.setDimensions(4, 5);
  view.start();
  expect(view.portalGroup.children).toHaveLength(2);
  expect((view.portalGroup.children[1] as InstancedMesh).count).toBe(12);
  expect(build).toHaveBeenCalledTimes(1);
  const block = view.portalGroup.children[0] as InstancedMesh;
  const disposeInstances = vi.spyOn(block, 'dispose');
  const disposeGeometry = vi.spyOn(block.geometry, 'dispose');
  const disposeMaterial = vi.spyOn(block.material as Material, 'dispose');
  view.setPortal('obsidian', 'nether_portal', 7, 6);
  view.start();
  expect(view.portalGroup.children).toHaveLength(2);
  expect((view.portalGroup.children[1] as InstancedMesh).count).toBe(40);
  expect(disposeInstances).toHaveBeenCalledTimes(1);
  expect(build).toHaveBeenCalledTimes(2);
  expect(disposeGeometry).toHaveBeenCalledTimes(1);
  expect(disposeMaterial).toHaveBeenCalledTimes(1);
  expect(pending).toHaveLength(2);
  expect(requestAnimationFrame).toHaveBeenCalledTimes(1);
  expect(view.cameraDistance).toBe(18);
  view.dispose();
});

test('unmount releases resources once and ignores late image events', () => {
  const { view, canvas, pending } = setup();
  const render = vi.spyOn(view.renderer, 'render');
  const disposeRenderer = vi.spyOn(view.renderer, 'dispose');
  const disconnect = vi.spyOn(view.resizeObserver!, 'disconnect');
  view.start();
  const textures = Object.values(view.textureCache).map((texture) =>
    vi.spyOn(texture, 'dispose')
  );
  canvas.dispatchEvent(new Event('pointerdown'));
  expect(view.isDragging).toBe(true);
  window.dispatchEvent(new Event('pointerup'));
  expect(view.isDragging).toBe(false);

  view.dispose();
  view.dispose();
  view.start();
  pending[0].onload?.();
  pending[1].onerror?.();
  canvas.dispatchEvent(new Event('pointerdown'));
  expect(view.isDragging).toBe(false);
  expect(pending).toHaveLength(2);
  expect(render).toHaveBeenCalledTimes(1);
  expect(disposeRenderer).toHaveBeenCalledTimes(1);
  expect(disconnect).toHaveBeenCalledTimes(1);
  expect(cancelAnimationFrame).toHaveBeenCalledWith(0);
  expect(view.portalGroup.children).toHaveLength(0);
  for (const dispose of textures) expect(dispose).toHaveBeenCalledTimes(1);
});
