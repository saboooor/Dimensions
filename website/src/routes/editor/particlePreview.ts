import type { LayerData } from './lib/types';
import type { Viewport } from './lib/viewport';

export class ParticlePreview {
  private request: number | null = null;
  private lastFrame: number | null = null;
  private elapsed = 0;
  private active = false;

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

  // Called for playback changes and for layer/dimension edits while paused.
  sync(paused: boolean) {
    this.active = true;
    if (!paused) {
      if (this.request === null) this.nextFrame();
      return;
    }
    // Recalculating the visible frame here would move randomized particles.
    const freeze = this.lastFrame !== null;
    this.cancel();
    if (!freeze) this.draw();
  }

  step() {
    if (!this.active || this.request !== null) return;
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
