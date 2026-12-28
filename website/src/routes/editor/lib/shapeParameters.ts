import type { ShapeConfig } from "./types";

export const ShapeDefaults: Record<string, ShapeConfig["params"]> = {
  ring: { radius: 1.5, density: 20, speed: 0.0 },
  spiral: { radius: 1.2, turns: 2, density: 30, speed: 1.0 },
  helix: { radius: 1.0, turns: 3, density: 20, speed: 1.0 },
  vortex: { maxRadius: 1.5, density: 30, twistFactor: 3, speed: 1.0 },
  rain: { density: 15, spread: 1.5, speed: 1.0 },
  border: { offsetRange: 0.05 },
  random: { count: 12, spread: 1.0, seed: 42 },
  custom: { expression: "", count: 10 },
};

// Playback and rendering must agree on omitted or legacy shape parameters.
export function shapeParameter(shape: ShapeConfig, key: string): number {
  const value = shape.params[key];
  if (typeof value === "number" && Number.isFinite(value)) return value;
  const fallback = ShapeDefaults[shape.type]?.[key] ?? ShapeDefaults.custom[key];
  return typeof fallback === "number" ? fallback : 0;
}

export const ShapeParamLabels: Record<string, string> = {
  radius: "Radius",
  density: "Particle Count",
  speed: "Speed",
  turns: "Turns",
  maxRadius: "Max Radius",
  twistFactor: "Twist",
  spread: "Spread",
  count: "Count",
  seed: "Seed",
  offsetRange: "Offset",
  expression: "Expression",
};

export const ShapeParamRanges: Record<string, { min: number; max: number; step: number }> = {
  radius: { min: 0.1, max: 4.0, step: 0.1 },
  density: { min: 1, max: 100, step: 1 },
  speed: { min: 0, max: 5.0, step: 0.1 },
  turns: { min: 1, max: 10, step: 1 },
  maxRadius: { min: 0.1, max: 4.0, step: 0.1 },
  twistFactor: { min: 1, max: 10, step: 0.5 },
  spread: { min: 0.1, max: 3.0, step: 0.1 },
  count: { min: 1, max: 100, step: 1 },
  seed: { min: 1, max: 9999, step: 1 },
  offsetRange: { min: 0, max: 0.5, step: 0.01 },
};
