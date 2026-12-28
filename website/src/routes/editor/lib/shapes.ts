import Circle from "lucide-icons-qwik/icons/Circle";
import Tornado from "lucide-icons-qwik/icons/Tornado";
import InfinityIcon from "lucide-icons-qwik/icons/InfinityIcon";
import Target from "lucide-icons-qwik/icons/Target";
import CloudRain from "lucide-icons-qwik/icons/CloudRain";
import Flame from "lucide-icons-qwik/icons/Flame";
import Dices from "lucide-icons-qwik/icons/Dices";
import Code from "lucide-icons-qwik/icons/Code";
import Sparkles from "lucide-icons-qwik/icons/Sparkles";
import CirclePlus from "lucide-icons-qwik/icons/CirclePlus";

export const ShapeDefaults: Record<string, Record<string, any>> = {
  ring: { radius: 1.5, density: 20, speed: 0.0 },
  spiral: { radius: 1.2, turns: 2, density: 30, speed: 1.0 },
  helix: { radius: 1.0, turns: 3, density: 20, speed: 1.0 },
  vortex: { maxRadius: 1.5, density: 30, twistFactor: 3, speed: 1.0 },
  rain: { density: 15, spread: 1.5, speed: 1.0 },
  border: { offsetRange: 0.05 },
  random: { count: 12, spread: 1.0, seed: 42 },
  custom: { expression: "", count: 10 },
};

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

export const ShapeIconComponents: Record<string, any> = {
  ring: Circle,
  spiral: Tornado,
  helix: InfinityIcon,
  vortex: Target,
  rain: CloudRain,
  border: Flame,
  random: Dices,
  custom: Code,
};

export const PresetIconComponents: Record<string, any> = {
  tornado: Tornado,
  circle: Circle,
  infinity: InfinityIcon,
  bullseye: Target,
  "cloud-rain": CloudRain,
  rain: CloudRain,
  fire: Flame,
  stars: Sparkles,
  "plus-circle": CirclePlus,
};
