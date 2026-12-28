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

export { ShapeDefaults, ShapeParamLabels, ShapeParamRanges } from "./shapeParameters";

export const ShapeIconComponents: Record<string, typeof Circle> = {
  ring: Circle,
  spiral: Tornado,
  helix: InfinityIcon,
  vortex: Target,
  rain: CloudRain,
  border: Flame,
  random: Dices,
  custom: Code,
};

export const PresetIconComponents: Record<string, typeof Circle> = {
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
