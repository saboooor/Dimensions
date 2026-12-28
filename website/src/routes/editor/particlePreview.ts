import { shapeParameter } from './lib/shapeParameters';
import type { LayerData } from './lib/types';
import type { Viewport } from './lib/viewport';

export function layerMoves({ enabled, shape, animation }: LayerData) {
  if (!enabled) return false;
  if (animation.float) return true;
  switch (shape.type) {
    case 'border':
      return shapeParameter(shape, 'offsetRange') !== 0;
    case 'rain':
      return shapeParameter(shape, 'speed') !== 0;
    case 'ring':
    case 'spiral':
    case 'helix':
    case 'vortex':
      return (
        (animation.rotate && animation.rotateSpeed !== 0) ||
        shapeParameter(shape, 'speed') !== 0
      );
    default:
      // Random points have a fixed seed, and custom points are stationary.
      return false;
  }
}

export class ParticlePreview {
  private request: number | null = null;
  private lastFrame: number | null = null;
  private elapsed = 0;
  private active = false;
  private paused = false;

  constructor(
    private view: Pick<Viewport, 'updateParticles' | 'clearParticles'>,
    private layers: () => LayerData[]
  ) {}

  private nextFrame() {
    this.request = requestAnimationFrame((now) => {
      if (this.request === null) return;
      if (this.lastFrame !== null)
        this.elapsed += (now - this.lastFrame) / 1000;
      this.lastFrame = now;
      this.draw();
      this.nextFrame();
    });
  }

  private draw() {
    this.view.updateParticles(this.layers(), this.elapsed);
  }

  private cancel() {
    if (this.request !== null) cancelAnimationFrame(this.request);
    this.request = null;
    this.lastFrame = null;
  }

  // Paused and stationary previews are refreshed by the editor on changes.
  sync(paused: boolean, moving = this.layers().some(layerMoves)) {
    this.active = true;
    this.paused = paused;
    if (!paused && moving) {
      if (this.request === null) this.nextFrame();
      return;
    }
    // Recalculating the visible frame here would move randomized particles.
    const freeze = paused && this.lastFrame !== null;
    this.cancel();
    if (!freeze) this.draw();
  }

  step() {
    if (!this.active || !this.paused) return;
    this.elapsed += 1 / 20;
    this.draw();
  }

  stop() {
    if (!this.active) return;
    this.active = false;
    this.cancel();
    this.elapsed = 0;
    this.view.clearParticles();
  }
}
