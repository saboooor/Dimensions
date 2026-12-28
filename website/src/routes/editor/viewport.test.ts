import { afterEach, expect, test, vi } from 'vite-plus/test';
import { Vector3, type InstancedMesh, type Material } from 'three';
import { Viewport } from './lib/viewport';

const initializeRenderer = vi.hoisted(() => vi.fn());

vi.mock('three', async (importOriginal) => ({
  ...(await importOriginal<typeof import('three')>()),
  WebGLRenderer: class {
    constructor() {
      initializeRenderer();
    }
    setPixelRatio = vi.fn();
    setSize = vi.fn();
    render = vi.fn();
    dispose = vi.fn();
  },
}));

afterEach(() => {
  vi.useRealTimers();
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

  view.resetCamera();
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

function flushFrame() {
  const callback = vi.mocked(requestAnimationFrame).mock.calls.at(-1)![0];
  callback(0);
}

test('static scenes sleep and coalesce resize, image and camera work', () => {
  const { view, pending, canvas } = setup();
  const render = vi.spyOn(view.renderer, 'render');
  view.start();
  expect(requestAnimationFrame).not.toHaveBeenCalled();
  expect(render).toHaveBeenCalledTimes(1);
  pending[0].onload?.();
  pending[1].onload?.();
  view.resize();
  view.resetCamera();
  expect(requestAnimationFrame).toHaveBeenCalledTimes(1);
  flushFrame();
  expect(render).toHaveBeenCalledTimes(2);
  expect(view.animId).toBeNull();
  canvas.dispatchEvent(Object.assign(new Event('wheel'), { deltaY: 10 }));
  expect(requestAnimationFrame).toHaveBeenCalledTimes(2);
  flushFrame();
  expect(render).toHaveBeenCalledTimes(3);
  expect(view.animId).toBeNull();
  view.dispose();
});

test('animated textures sleep between frames and stop when hidden', () => {
  vi.useFakeTimers({ toFake: ['performance', 'setTimeout', 'clearTimeout'] });
  const { view, pending } = setup();
  const render = vi.spyOn(view.renderer, 'render');
  view.start();
  Object.assign(pending[1], { width: 16, height: 64 });
  pending[1].onload?.();
  flushFrame();
  expect(render).toHaveBeenCalledTimes(2);
  expect(view.animId).toBeNull();
  vi.advanceTimersByTime(10);
  view.resetCamera();
  expect(view.animId).toBe(0);
  flushFrame();
  expect(render).toHaveBeenCalledTimes(3);
  vi.advanceTimersByTime(56);
  expect(view.animId).toBeNull();
  vi.advanceTimersByTime(1);
  expect(view.animId).toBe(0);
  flushFrame();
  expect(render).toHaveBeenCalledTimes(4);
  expect(view.animatedTextures[0].texture.offset.y).toBe(0.5);
  view.setDimensions(2, 3);
  flushFrame();
  expect(vi.getTimerCount()).toBe(0);
  expect(view.animatedTextures).toHaveLength(0);
  view.setDimensions(6, 6);
  flushFrame();
  expect(vi.getTimerCount()).toBe(1);
  view.stop();
  expect(vi.getTimerCount()).toBe(0);
  view.start();
  expect(vi.getTimerCount()).toBe(1);
  view.dispose();
  expect(vi.getTimerCount()).toBe(0);
});

test('late loads from a previous design stay cached without restarting the loop', () => {
  const { view, pending } = setup();
  view.start();
  view.setMaterials('stone', 'glass');
  flushFrame();
  Object.assign(pending[1], { width: 16, height: 64 });
  pending[1].onload?.();
  expect(view.animatedTextures).toHaveLength(0);
  expect(view.animId).toBeNull();
  view.setMaterials('stone', 'nether_portal');
  flushFrame();
  expect(pending).toHaveLength(3);
  expect(view.animatedTextures).toHaveLength(1);
  expect(view.animId).toBeNull();
  view.dispose();
});

test('particle changes and context restoration wake an idle preview', () => {
  const { view, canvas } = setup();
  const render = vi.spyOn(view.renderer, 'render');
  view.start();
  view.updateParticles(
    [
      {
        name: 'ring',
        enabled: true,
        section: 'portal',
        particle: { type: 'REDSTONE', color: { r: 255, g: 0, b: 0 }, size: 1 },
        shape: { type: 'ring', params: { density: 12, radius: 2 } },
        position: { x: 0, y: 0, z: 0 },
        animation: { rotate: true, rotateSpeed: 1, float: false },
      },
    ],
    0
  );
  flushFrame();
  expect(render).toHaveBeenCalledTimes(2);
  view.clearParticles();
  flushFrame();
  expect(render).toHaveBeenCalledTimes(3);
  view.clearParticles();
  expect(view.animId).toBeNull();
  canvas.dispatchEvent(new Event('webglcontextrestored'));
  flushFrame();
  expect(render).toHaveBeenCalledTimes(4);
  view.dispose();
});

function expectFrameVisible(view: Viewport) {
  view.camera.updateMatrixWorld();
  for (const x of [-view.portalWidth / 2, view.portalWidth / 2]) {
    for (const y of [-view.portalHeight / 2, view.portalHeight / 2]) {
      for (const z of [-0.5, 0.5]) {
        const point = new Vector3(x, y, z)
          .applyQuaternion(view.portalGroup.quaternion)
          .project(view.camera);
        expect(Math.abs(point.x)).toBeLessThan(0.91);
        expect(Math.abs(point.y)).toBeLessThan(0.91);
        expect(Math.abs(point.z)).toBeLessThan(1);
      }
    }
  }
}

test('automatic framing keeps every corner in view across portal sizes and narrow screens', () => {
  const { view, canvas } = setup();
  const parent = canvas.parentElement!;
  expect(view.cameraDistance).toBe(12);
  for (const [w, h] of [
    [800, 500],
    [248, 640],
    [1400, 360],
  ]) {
    Object.assign(parent, { clientWidth: w, clientHeight: h });
    view.resize();
    for (const [width, height] of [
      [20, 20],
      [2, 20],
      [20, 3],
      [4, 5],
    ]) {
      view.setDimensions(width, height);
      expectFrameVisible(view);
    }
  }
  expect(view.cameraDistance).toBe(12);
  view.dispose();
});

test('manual zoom survives edits until reset and a canceled drag releases the camera', () => {
  const { view, canvas } = setup();
  const parent = canvas.parentElement!;
  Object.assign(parent, { clientWidth: 248, clientHeight: 640 });
  view.resize();
  view.setDimensions(20, 20);
  expect(view.cameraDistance).toBeGreaterThan(40);
  const fitted = view.cameraDistance;
  view.zoomBy(2);
  expect(view.cameraDistance).toBe(fitted + 2);
  view.zoomBy(-1000);
  expect(view.cameraDistance).toBe(4);
  view.setDimensions(18, 19);
  expect(view.cameraDistance).toBe(4);
  canvas.dispatchEvent(new Event('pointerdown'));
  window.dispatchEvent(new Event('pointercancel'));
  expect(view.isDragging).toBe(false);
  view.cameraAngleX = 1.1;
  view.resetCamera();
  expectFrameVisible(view);
  Object.assign(parent, { clientWidth: 0, clientHeight: 0 });
  view.resize();
  expect(Number.isFinite(view.camera.aspect)).toBe(true);
  Object.assign(parent, { clientWidth: 800, clientHeight: 500 });
  view.resize();
  expectFrameVisible(view);
  view.dispose();
});

test('failed WebGL setup leaves the editor available and mounting a fresh canvas works', () => {
  const { view, canvas } = setup();
  view.dispose();
  const ready = vi.fn<(view?: Viewport) => void>();
  vi.spyOn(console, 'warn').mockImplementation(() => {});
  initializeRenderer.mockImplementationOnce(() => {
    throw new Error('WebGL disabled');
  });
  const unmount = Viewport.mount(canvas, ready);
  expect(ready).toHaveBeenCalledWith(undefined);
  unmount();
  const retry = Viewport.mount(canvas, ready);
  expect(ready.mock.lastCall?.[0]).toBeInstanceOf(Viewport);
  retry();
});

test('WebGL loss suspends rendering and restoration reuses the view until unmount', () => {
  const { view, canvas } = setup();
  view.dispose();
  const ready = vi.fn<(view?: Viewport) => void>((available) =>
    available?.start()
  );
  const unmount = Viewport.mount(canvas, ready);
  const initial = ready.mock.calls[0][0]!;
  const render = vi.spyOn(initial.renderer, 'render').mockClear();
  const dispose = vi.spyOn(initial.renderer, 'dispose');
  initial.resetCamera();
  const lost = new Event('webglcontextlost', { cancelable: true });
  canvas.dispatchEvent(lost);
  expect(lost.defaultPrevented).toBe(true);
  expect(initial.animId).toBeNull();
  expect(ready.mock.lastCall).toEqual([undefined]);
  canvas.dispatchEvent(new Event('webglcontextrestored'));
  expect(ready.mock.lastCall?.[0]).toBe(initial);
  expect(render).toHaveBeenCalledTimes(1);
  unmount();
  canvas.dispatchEvent(new Event('webglcontextrestored'));
  canvas.dispatchEvent(new Event('webglcontextlost'));
  expect(ready).toHaveBeenCalledTimes(3);
  expect(dispose).toHaveBeenCalledTimes(1);
});

test('a maximum-size frame stays visible through the full zoom range on a narrow screen', () => {
  const { view, canvas } = setup();
  Object.assign(canvas.parentElement!, { clientWidth: 150, clientHeight: 780 });
  view.resize();
  view.setDimensions(128, 128);
  expectFrameVisible(view);
  expect(view.portalGroup.children).toHaveLength(2);
  const inside = view.portalGroup.children[1] as InstancedMesh;
  expect(inside.count).toBe(126 * 126 * 2);
  view.zoomBy(10000);
  expectFrameVisible(view);
  view.dispose();
});

test('horizontal previews turn the frame and particles together while exporting local offsets', () => {
  const { view, canvas } = setup();
  Object.assign(canvas.parentElement!, { clientWidth: 248, clientHeight: 640 });
  view.resize();
  view.setDimensions(42, 42);
  view.updateParticles(
    [
      {
        name: 'ring',
        enabled: true,
        section: 'portal',
        particle: { type: 'REDSTONE', color: { r: 1, g: 2, b: 3 }, size: 1 },
        shape: { type: 'ring', params: { density: 12, radius: 2 } },
        position: { x: 1, y: 2, z: 3 },
        animation: { rotate: false, rotateSpeed: 0, float: false },
      },
    ],
    0
  );
  const original = view.captureParticles();
  const batches = [...view.portalGroup.children];
  view.setHorizontal(true);
  expectFrameVisible(view);
  for (const group of [view.portalGroup, view.particleGroup]) {
    const point = group.localToWorld(new Vector3(1, 2, 3));
    expect(point.x).toBeCloseTo(1);
    expect(point.y).toBeCloseTo(3);
    expect(point.z).toBeCloseTo(-2);
  }
  expect(view.captureParticles()).toEqual(original);
  const distance = view.cameraDistance;
  view.zoomBy(-1);
  view.setHorizontal(true);
  expect(view.cameraDistance).toBe(distance - 1);
  view.resetCamera();
  expectFrameVisible(view);
  view.setHorizontal(false);
  expectFrameVisible(view);
  expect(view.portalGroup.rotation.x).toBe(0);
  expect(view.particleGroup.rotation.x).toBe(0);
  expect(view.portalGroup.children[0]).toBe(batches[0]);
  expect(view.portalGroup.children[1]).toBe(batches[1]);
  view.dispose();
});

test('fixed-rate atlas animation sleeps between texture frames', () => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'performance'] });
  const { view, pending } = setup();
  const render = vi.spyOn(view.renderer, 'render');
  view.start();
  Object.assign(pending[0], { width: 16, height: 128 });
  Object.assign(pending[1], { width: 16, height: 64 });
  pending[0].onload?.();
  pending[1].onload?.();
  flushFrame();
  const frames = [];
  let elapsed = 0;
  for (let i = 1; i <= 120; i++) {
    const ms = Math.ceil((i * 1000) / 120);
    vi.advanceTimersByTime(ms - elapsed);
    elapsed = ms;
    const previous = render.mock.calls.length;
    if (view.animId !== null) flushFrame();
    if (render.mock.calls.length !== previous)
      frames.push(view.animatedTextures[1].texture.offset.y);
  }
  const requests = vi.mocked(requestAnimationFrame).mock.calls.length;
  expect(frames).toEqual(
    Array.from({ length: 15 }, (_, i) => (3 - ((i + 1) % 4)) / 4)
  );
  expect(requests).toBe(16);
  view.dispose();
  expect(vi.getTimerCount()).toBe(0);
});
