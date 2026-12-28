import * as THREE from "three";
import { Utils } from "./utils";
import { ShapeDefaults, ShapeParamRanges } from "./shapeParameters";
import { maxFrameSize } from "../frameSize";
import { portalFaces } from "../portalFaces";
import type { LayerData, ParticleConfig, ParticleFrame, ParticlePoint } from "./types";

import blocksRegistry from "~/lib/blocks.json";

declare global {
  interface Window {
    TEXTURE_BASE?: string;
  }
}

interface AnimatedTexture {
  texture: THREE.Texture;
  numFrames: number;
  framerate: number;
}

type ParticleCloud = THREE.Points<THREE.BufferGeometry, THREE.PointsMaterial>;

export class Viewport {
  canvas!: HTMLCanvasElement;
  scene!: THREE.Scene;
  camera!: THREE.PerspectiveCamera;
  renderer!: THREE.WebGLRenderer;
  portalGroup!: THREE.Group;
  particleGroup!: THREE.Group;
  private readonly visibleParticles: ParticleConfig[] = [];

  textureLoader = new THREE.TextureLoader();
  textureCache: Record<string, THREE.Texture> = {};
  animatedTextures: AnimatedTexture[] = [];
  private textureEpoch?: number;
  private textureTimer?: ReturnType<typeof setTimeout>;

  width = 0;
  height = 0;

  private horizontal = false;
  portalWidth = 4;
  portalHeight = 5;
  frameMat = "stone";
  insideMat = "nether_portal";
  lighterMat = "flint_and_steel";

  isDragging = false;
  lastMouseX = 0;
  lastMouseY = 0;
  cameraAngleY = 0.4;
  cameraAngleX = 0.3;
  cameraDistance = 12;
  private fittedDistance = 12;

  animId: number | null = null;
  resizeObserver: ResizeObserver | null = null;
  private running = false;
  private dirty = false;
  private readonly visibleTextures = new Set<THREE.Texture>();
  private readonly events = new AbortController();

  constructor(canvasEl?: HTMLCanvasElement | null) {
    if (!canvasEl) return;
    try {
      this.initialize(canvasEl);
    } catch (error) {
      this.dispose();
      throw error;
    }
  }

  static mount(canvas: HTMLCanvasElement, ready: (view?: Viewport) => void): () => void {
    let view: Viewport;
    try {
      view = new Viewport(canvas);
    } catch (error) {
      console.warn("Could not start the portal preview", error);
      ready(undefined);
      return () => {};
    }
    const { signal } = view.events;
    canvas.addEventListener("webglcontextlost", (event) => {
      event.preventDefault();
      view.stop();
      ready(undefined);
    }, { signal });
    canvas.addEventListener("webglcontextrestored", () => ready(view), { signal });
    ready(view);
    return () => view.dispose();
  }

  private initialize(canvasEl: HTMLCanvasElement): void {
    this.canvas = canvasEl;

    // 1. Scene setup
    this.scene = new THREE.Scene();

    // 2. Camera setup
    this.camera = new THREE.PerspectiveCamera(45, 1, 0.1, 1000);

    // 3. Renderer setup
    this.renderer = new THREE.WebGLRenderer({
      canvas: canvasEl,
      antialias: true,
      alpha: true,
      preserveDrawingBuffer: true,
    });
    this.renderer.setPixelRatio(window.devicePixelRatio);

    // 4. Lighting setup (matching birdThreeJS / banner generator)
    const ambientLight = new THREE.AmbientLight(0xffffff, 0.6);
    this.scene.add(ambientLight);

    const directionalLight = new THREE.DirectionalLight(0xffffff, 0.6);
    directionalLight.position.set(5, 10, 7);
    this.scene.add(directionalLight);

    const hemisphereLight = new THREE.HemisphereLight(0xffffff, 0x444444, 0.4);
    this.scene.add(hemisphereLight);

    // 5. Portal Parent Group
    this.portalGroup = new THREE.Group();
    this.scene.add(this.portalGroup);

    // 6. Particle Group
    this.particleGroup = new THREE.Group();
    this.scene.add(this.particleGroup);

    const { signal } = this.events;
    canvasEl.addEventListener("pointerdown", (e: MouseEvent) => {
      this.isDragging = true;
      this.lastMouseX = e.clientX;
      this.lastMouseY = e.clientY;
    }, { signal });

    window.addEventListener("pointermove", (e: MouseEvent) => {
      if (!this.isDragging) return;
      const dx = e.clientX - this.lastMouseX;
      const dy = e.clientY - this.lastMouseY;
      this.cameraAngleY -= dx * 0.008;
      this.cameraAngleX = Utils.clamp(this.cameraAngleX + dy * 0.008, -1.3, 1.3);
      this.lastMouseX = e.clientX;
      this.lastMouseY = e.clientY;
      this._updateCameraPosition();
    }, { signal });

    const endDrag = () => {
      this.isDragging = false;
    };
    window.addEventListener("pointerup", endDrag, { signal });
    window.addEventListener("pointercancel", endDrag, { signal });
    window.addEventListener("blur", endDrag, { signal });

    canvasEl.addEventListener(
      "wheel",
      (e: WheelEvent) => {
        e.preventDefault();
        this.zoomBy(e.deltaY * 0.01);
      },
      { passive: false, signal },
    );

    canvasEl.addEventListener("webglcontextrestored", () => this.requestDraw(), { signal });

    this._updateCameraPosition();
    this.observeSize();
  }

  private observeSize(): void {
    const parent = this.canvas.parentElement;
    if (parent) {
      this.resizeObserver = new ResizeObserver(() => {
        this.resize();
      });
      this.resizeObserver.observe(parent);
    }

    this.resize();
  }

  _updateCameraPosition(): void {
    if (!this.camera) return;
    const radius = this.cameraDistance;
    const x = radius * Math.sin(this.cameraAngleY) * Math.cos(this.cameraAngleX);
    const y = radius * Math.sin(this.cameraAngleX);
    const z = radius * Math.cos(this.cameraAngleY) * Math.cos(this.cameraAngleX);
    this.camera.position.set(x, y, z);
    this.camera.lookAt(0, 0, 0);
    this.requestDraw();
  }

  _resolveTextureName(name: string): string {
    const cleanName = name
      .toLowerCase()
      .trim()
      .replace(/^minecraft:/, "");
    const registryMatch = (blocksRegistry as any[]).find(
      (b) =>
        b.key.toLowerCase() === cleanName ||
        b.icon.toLowerCase() === cleanName ||
        b.id.toLowerCase() === "minecraft:" + cleanName ||
        b.id.toLowerCase() === cleanName,
    );
    if (registryMatch && registryMatch.icon) {
      return registryMatch.icon;
    }
    return cleanName;
  }

  _getTexture(name: string, folder = "blocks"): THREE.Texture {
    const resolvedName = this._resolveTextureName(name);
    const key = folder + "/" + resolvedName;
    if (this.textureCache[key]) return this.textureCache[key];

    const base = window.TEXTURE_BASE || "/editor/Images/";

    const cleanName = name
      .toLowerCase()
      .trim()
      .replace(/^minecraft:/, "");
    const candidates = [
      resolvedName,
      cleanName,
      cleanName + "_side",
      cleanName + "_top",
      cleanName + "_front",
      cleanName + "_block",
      cleanName + "_0",
      cleanName + "_stage0",
    ];

    const uniqueCandidates = [...new Set(candidates)];

    const texture = new THREE.Texture();
    texture.magFilter = THREE.NearestFilter;
    texture.minFilter = THREE.NearestFilter;
    texture.colorSpace = THREE.SRGBColorSpace;

    let candidateIndex = 0;

    const tryNextCandidate = () => {
      if (this.events.signal.aborted) return;
      if (candidateIndex >= uniqueCandidates.length) {
        console.warn(`[Viewport] Could not load texture for block '${name}'`);
        return;
      }
      const candidate = uniqueCandidates[candidateIndex++];
      const url = base + folder + "/" + candidate + ".png";

      const img = new Image();
      img.onload = () => {
        if (this.events.signal.aborted) return;
        texture.image = img;
        texture.needsUpdate = true;
        if (this.visibleTextures.has(texture)) {
          this._registerAnimatedTextureIfNeeded(texture);
          this.requestDraw();
        }
      };
      img.onerror = () => {
        tryNextCandidate();
      };
      img.src = url;
    };

    tryNextCandidate();

    this.textureCache[key] = texture;
    return texture;
  }

  _registerAnimatedTextureIfNeeded(tex: THREE.Texture): void {
    const img = tex.image as HTMLImageElement | undefined;
    if (img && img.height > img.width && img.height % img.width === 0) {
      const numFrames = img.height / img.width;
      if (numFrames > 1) {
        tex.repeat.set(1, 1 / numFrames);
        tex.offset.y = (numFrames - 1) / numFrames;

        if (!this.animatedTextures.some((a) => a.texture === tex)) {
          this.animatedTextures.push({
            texture: tex,
            numFrames,
            framerate: 15,
          });
        }
      }
    }
  }

  setHorizontal(horizontal: boolean): void {
    if (this.events.signal.aborted || this.horizontal === horizontal) return;
    this.horizontal = horizontal;
    // Rotate the groups together. The exported points remain in the local
    // (right, up, depth) coordinates used by the server's playLocal command.
    const angle = horizontal ? -Math.PI / 2 : 0;
    this.portalGroup.rotation.x = angle;
    this.particleGroup.rotation.x = angle;
    this.resetCamera();
  }

  setDimensions(pw: number, ph: number): void {
    this.setPortal(this.frameMat, this.insideMat, pw, ph);
  }

  setMaterials(frame?: string, inside?: string, lighter?: string): void {
    if (lighter) this.lighterMat = lighter.toLowerCase();
    this.setPortal(frame || this.frameMat, inside || this.insideMat, this.portalWidth, this.portalHeight);
  }

  setPortal(frame: string, inside: string, pw: number, ph: number): void {
    if (this.events.signal.aborted) return;
    const width = Number.isSafeInteger(pw) && pw > 0 && pw <= maxFrameSize ? pw : 4;
    const height = Number.isSafeInteger(ph) && ph > 0 && ph <= maxFrameSize ? ph : 5;
    const frameMat = frame.toLowerCase();
    const insideMat = inside.toLowerCase();
    if (this.portalGroup?.children.length && this.portalWidth === width &&
        this.portalHeight === height && this.frameMat === frameMat && this.insideMat === insideMat) {
      return;
    }
    const resized = this.portalWidth !== width || this.portalHeight !== height;
    this.portalWidth = width;
    this.portalHeight = height;
    if (resized) this.fitPortal();
    this.frameMat = frameMat;
    this.insideMat = insideMat;
    this._buildPortal();
  }

  private clearPortal(): void {
    this.cancelTextureTimer();
    this.animatedTextures = [];
    this.visibleTextures.clear();
    if (!this.portalGroup) return;
    // Release instance buffers independently from the shared plane geometry.
    const geometries = new Set<THREE.BufferGeometry>();
    const materials = new Set<THREE.Material>();
    for (const child of this.portalGroup.children as THREE.Mesh[]) {
      if (child instanceof THREE.InstancedMesh) child.dispose();
      geometries.add(child.geometry);
      if (Array.isArray(child.material)) {
        child.material.forEach((material) => materials.add(material));
      } else {
        materials.add(child.material);
      }
    }
    this.portalGroup.clear();
    geometries.forEach((geometry) => geometry.dispose());
    materials.forEach((material) => material.dispose());
  }

  _buildPortal(): void {
    if (!this.portalGroup) return;
    this.clearPortal();

    const pw = this.portalWidth;
    const ph = this.portalHeight;

    const frameTex = this._getTexture(this.frameMat, "blocks");
    const insideTex = this._getTexture(this.insideMat, "blocks");

    this.visibleTextures.add(frameTex);
    if (pw > 2 && ph > 2) this.visibleTextures.add(insideTex);
    for (const texture of this.visibleTextures) this._registerAnimatedTextureIfNeeded(texture);

    const frameMaterial = new THREE.MeshStandardMaterial({
      map: frameTex,
      roughness: 0.6,
      metalness: 0.1,
      side: THREE.FrontSide,
    });

    const insideMaterial = new THREE.MeshStandardMaterial({
      map: insideTex,
      roughness: 0.2,
      transparent: true,
      opacity: 0.85,
      side: THREE.FrontSide,
      depthWrite: false,
      alphaTest: 0.05,
    });

    this.portalGroup.add(...portalFaces(pw, ph, frameMaterial, insideMaterial));
    this.requestDraw();
  }

  resize(): void {
    if (!this.canvas || !this.renderer || !this.camera) return;
    const container = this.canvas.parentElement;
    if (!container) return;

    this.width = container.clientWidth;
    this.height = container.clientHeight;

    if (!this.width || !this.height) return;
    this.camera.aspect = this.width / this.height;
    this.fitPortal();

    this.renderer.setSize(this.width, this.height, false);
    this.requestDraw();
  }

  // Find the distance needed for all eight corners in camera space, leaving
  // ten percent on each edge for the controls. Keep a user's manual zoom.
  private fitPortal(reset = false): void {
    if (!this.camera || !this.width || !this.height) return;
    const auto = reset || this.cameraDistance === this.fittedDistance;
    const inverse = this.camera.quaternion.clone().invert();
    const slope = 0.8 * Math.tan(THREE.MathUtils.degToRad(this.camera.fov / 2));
    const corner = new THREE.Vector3();
    let distance = 12;
    for (const x of [-this.portalWidth / 2, this.portalWidth / 2]) {
      for (const y of [-this.portalHeight / 2, this.portalHeight / 2]) {
        for (const z of [-0.5, 0.5]) {
          corner.set(x, y, z).applyQuaternion(this.portalGroup.quaternion).applyQuaternion(inverse);
          const extent = Math.max(Math.abs(corner.y), Math.abs(corner.x) / this.camera.aspect);
          distance = Math.max(distance, corner.z + extent / slope);
        }
      }
    }
    this.fittedDistance = distance;
    // Very wide frames on narrow canvases can be over 1,000 units away.
    // Include the full zoom-out distance and keep manual zoom visible after a resize.
    this.camera.far = Math.max(1000, Math.max(distance * 1.5, this.cameraDistance) +
      Math.hypot(this.portalWidth, this.portalHeight, 1));
    this.camera.updateProjectionMatrix();
    if (auto) {
      this.cameraDistance = distance;
      this._updateCameraPosition();
    }
  }

  zoomBy(delta: number): void {
    if (!Number.isFinite(delta)) return;
    const max = Math.max(40, this.fittedDistance * 1.5);
    this.cameraDistance = Utils.clamp(this.cameraDistance + delta, 4, max);
    this._updateCameraPosition();
  }

  resetCamera(): void {
    this.cameraAngleY = 0.4;
    this.cameraAngleX = this.horizontal ? 0.95 : 0.3;
    this.cameraDistance = this.fittedDistance = 12;
    this._updateCameraPosition();
    this.fitPortal(true);
  }

  /**
   * Update live particle rendering from layer data + elapsed time.
   */
  updateParticles(layers: LayerData[], elapsed: number): void {
    if (!this.particleGroup) return;

    let active = 0;
    for (const layer of layers) {
      if (!layer.enabled) continue;

      const pts = this._calcParticlePoints(layer, this.portalWidth, this.portalHeight, elapsed);
      if (pts.length === 0) continue;

      // Reuse one cloud per visible layer, including presets without stable layer IDs.
      let cloud = this.particleGroup.children[active] as ParticleCloud | undefined;
      if (!cloud) {
        cloud = new THREE.Points(
          new THREE.BufferGeometry(),
          new THREE.PointsMaterial({
            sizeAttenuation: true,
            transparent: true,
            opacity: 0.9,
            depthWrite: false,
          }),
        );
        this.particleGroup.add(cloud);
      }
      this.visibleParticles[active++] = layer.particle;

      let positions = cloud.geometry.getAttribute("position");
      if (!positions || positions.count !== pts.length) {
        // Three.js cannot resize an uploaded attribute. Release the old GPU buffer.
        if (positions) {
          cloud.geometry.dispose();
          cloud.geometry = new THREE.BufferGeometry();
        }
        positions = new THREE.BufferAttribute(new Float32Array(pts.length * 3), 3);
        positions.setUsage(THREE.DynamicDrawUsage);
        cloud.geometry.setAttribute("position", positions);
      }
      for (let i = 0; i < pts.length; i++) {
        const floatOffset = layer.animation.float ? Math.sin(elapsed * 1.5 + i * 0.7) * 0.15 : 0;
        positions.setXYZ(
          i,
          pts[i].x + layer.position.x,
          pts[i].y + layer.position.y + floatOffset,
          pts[i].z + layer.position.z,
        );
      }
      positions.needsUpdate = true;
      cloud.geometry.boundingSphere = null;

      const c = layer.particle.color;
      cloud.material.color.setRGB(c.r / 255, c.g / 255, c.b / 255);
      cloud.material.size = (layer.particle.size || 1.0) * 0.12;
    }
    if (active || this.particleGroup.children.length) this.requestDraw();
    this.trimParticles(active);
  }

  // Copy the exact preview, including floating and randomized points. Each cloud
  // appears once per frame, even for presets originally marked as tile effects.
  captureParticles(): ParticleFrame[] {
    return this.visibleParticles.map(({ type, color, size }, index) => {
      const cloud = this.particleGroup.children[index] as ParticleCloud;
      const positions = cloud.geometry.getAttribute("position");
      const points = Array.from({ length: positions.count }, (_, i) => ({
        x: positions.getX(i),
        y: positions.getY(i),
        z: positions.getZ(i),
      }));
      return { particle: { type, color: { ...color }, size }, points };
    });
  }

  private trimParticles(keep: number): void {
    this.visibleParticles.length = keep;
    if (!this.particleGroup) return;
    const children = this.particleGroup.children;
    while (children.length > keep) {
      const cloud = children[children.length - 1] as ParticleCloud;
      cloud.geometry.dispose();
      cloud.material.dispose();
      this.particleGroup.remove(cloud);
    }
  }

  clearParticles(): void {
    if (this.particleGroup?.children.length) this.requestDraw();
    this.trimParticles(0);
  }

  _calcParticlePoints(layer: LayerData, pw: number, ph: number, t: number): ParticlePoint[] {
    const { type, params } = layer.shape;
    const defaults = ShapeDefaults[type] ?? ShapeDefaults.custom;
    const parameter = (key: string): number => {
      const value = params[key];
      const fallback = defaults[key] ?? ShapeDefaults.custom[key];
      return typeof value === "number" && Number.isFinite(value)
        ? value
        : typeof fallback === "number" ? fallback : 0;
    };
    // A manually typed value reaches the live preview before save validation.
    const pointCount = (key: "density" | "count") => {
      const range = ShapeParamRanges[key];
      return Utils.clamp(Math.round(parameter(key)), range.min, range.max);
    };
    const rotateOffset = layer.animation.rotate ? t * layer.animation.rotateSpeed : 0;

    const pts: ParticlePoint[] = [];

    if (type === "ring") {
      const count = pointCount("density");
      const radius = parameter("radius");
      const speed = parameter("speed");
      const ao = t * speed + rotateOffset;
      for (let i = 0; i < count; i++) {
        const angle = (i / count) * Math.PI * 2 + ao;
        pts.push({ x: radius * Math.cos(angle), y: radius * Math.sin(angle), z: 0 });
      }
    } else if (type === "spiral") {
      const count = pointCount("density");
      const maxR = parameter("radius");
      const turns = parameter("turns");
      const speed = parameter("speed");
      const ao = t * speed * Math.PI * 2 + rotateOffset;
      for (let i = 0; i < count; i++) {
        const frac = i / count;
        const angle = frac * turns * Math.PI * 2 + ao;
        pts.push({ x: frac * maxR * Math.cos(angle), y: frac * maxR * Math.sin(angle), z: 0 });
      }
    } else if (type === "helix") {
      const count = pointCount("density");
      const radius = parameter("radius");
      const turns = parameter("turns");
      const speed = parameter("speed");
      const height = Math.max(ph - 2, 2);
      const ao = t * speed * Math.PI * 2 + rotateOffset;
      for (let i = 0; i < count; i++) {
        const frac = i / count;
        const y = (frac - 0.5) * height;
        const angle = frac * turns * Math.PI * 2 + ao;
        pts.push({ x: radius * Math.cos(angle), y, z: radius * Math.sin(angle) });
      }
    } else if (type === "vortex") {
      const count = pointCount("density");
      const maxR = parameter("maxRadius");
      const twist = parameter("twistFactor");
      const speed = parameter("speed");
      for (let i = 0; i < count; i++) {
        const frac = (i / count + t * speed * 0.2) % 1.0;
        const r = (1 - frac) * maxR;
        const angle = frac * twist * Math.PI * 2 + rotateOffset;
        pts.push({ x: r * Math.cos(angle), y: (frac - 0.5) * 2.0, z: r * Math.sin(angle) });
      }
    } else if (type === "rain") {
      const count = pointCount("density");
      const spread = parameter("spread");
      const speed = parameter("speed");
      const height = Math.max(ph - 2, 2);
      for (let i = 0; i < count; i++) {
        const seedX = Math.sin(i * 12.9898 + 78.233) * 43758.5453;
        const x = (seedX - Math.floor(seedX) - 0.5) * 2 * spread;
        const fallSpeed = 0.5 + (seedX * 10 - Math.floor(seedX * 10)) * 0.5;
        const progress = (t * speed * fallSpeed + i / count) % 1.0;
        const y = (0.5 - progress) * height;
        pts.push({ x, y, z: 0 });
      }
    } else if (type === "border") {
      const range = parameter("offsetRange");
      const halfW = pw * 0.5;
      const halfH = ph * 0.5;
      const perimeter = (pw + ph) * 2;
      const count = Math.floor(perimeter / 0.4);
      for (let i = 0; i < count; i++) {
        const dist = (i / count) * perimeter;
        let x = 0,
          y = 0;
        if (dist < pw) {
          x = dist - halfW;
          y = -halfH;
        } else if (dist < pw + ph) {
          x = halfW;
          y = dist - pw - halfH;
        } else if (dist < pw * 2 + ph) {
          x = halfW - (dist - (pw + ph));
          y = halfH;
        } else {
          x = -halfW;
          y = halfH - (dist - (pw * 2 + ph));
        }
        pts.push({
          x: x + (Math.random() - 0.5) * 2 * range,
          y: y + (Math.random() - 0.5) * 2 * range,
          z: 0,
        });
      }
    } else if (type === "random") {
      const count = pointCount("count");
      const spread = parameter("spread");
      const seed = parameter("seed");
      for (let i = 0; i < count; i++) {
        const s1 = Math.sin((i + seed) * 12.9898) * 43758.5453;
        const s2 = Math.sin((i + seed) * 78.233) * 43758.5453;
        const s3 = Math.sin((i + seed) * 37.719) * 43758.5453;
        pts.push({
          x: (s1 - Math.floor(s1) - 0.5) * 2 * spread,
          y: (s2 - Math.floor(s2) - 0.5) * 2 * spread,
          z: (s3 - Math.floor(s3) - 0.5) * 2 * spread,
        });
      }
    } else {
      const count = pointCount("count");
      for (let i = 0; i < count; i++) {
        pts.push({ x: (i / count - 0.5) * 2, y: 0, z: 0 });
      }
    }

    return pts;
  }

  private cancelTextureTimer(): void {
    if (this.textureTimer === undefined) return;
    clearTimeout(this.textureTimer);
    this.textureTimer = undefined;
  }

  // Edits and input can request a draw immediately, independently of the texture timer.
  private requestDraw(dirty = true): void {
    if (!this.running) return;
    this.dirty ||= dirty;
    if (this.animId !== null) return;
    this.animId = requestAnimationFrame(() => {
      this.animId = null;
      if (this.running) this.draw(this.dirty);
    });
  }

  render(): void {
    this.draw(true);
  }

  private draw(changed: boolean): void {
    if (!this.renderer || !this.scene || !this.camera || this.events.signal.aborted) return;
    this.dirty = false;

    if (this.animatedTextures.length > 0) {
      const now = performance.now();
      this.textureEpoch ??= now;
      const elapsed = now - this.textureEpoch;
      let next = Infinity;
      for (const anim of this.animatedTextures) {
        const frame = Math.floor(elapsed * anim.framerate / 1000);
        next = Math.min(next, (frame + 1) * 1000 / anim.framerate);
        const currentFrame = frame % anim.numFrames;
        const offset = (anim.numFrames - 1 - currentFrame) / anim.numFrames;
        if (anim.texture.offset.y !== offset) {
          anim.texture.offset.y = offset;
          changed = true;
        }
      }
      // One wake-up for all visible atlases. Absolute frame times avoid drift after a slow draw.
      if (this.running && this.textureTimer === undefined) {
        this.textureTimer = setTimeout(() => {
          this.textureTimer = undefined;
          this.requestDraw(false);
        }, Math.ceil(next - elapsed));
      }
    }

    if (changed) this.renderer.render(this.scene, this.camera);
  }

  start(): void {
    if (!this.canvas || this.running || this.events.signal.aborted) return;
    if (!this.resizeObserver) this.observeSize();
    if (!this.portalGroup.children.length) this._buildPortal();
    this.running = true;
    this.render();
  }

  stop(): void {
    this.running = false;
    this.cancelTextureTimer();
    if (this.animId !== null) {
      cancelAnimationFrame(this.animId);
      this.animId = null;
    }
    if (this.resizeObserver) {
      this.resizeObserver.disconnect();
      this.resizeObserver = null;
    }
  }

  dispose(): void {
    if (this.events.signal.aborted) return;
    this.events.abort();
    this.stop();
    this.clearPortal();
    this.clearParticles();
    Object.values(this.textureCache).forEach((texture) => texture.dispose());
    this.textureCache = {};
    this.renderer?.dispose();
  }

  captureImage(): string {
    if (this.renderer && this.scene && this.camera) {
      this.renderer.render(this.scene, this.camera);
      return this.renderer.domElement.toDataURL("image/png");
    }
    return "";
  }
}
