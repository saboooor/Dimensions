// The plugin stores corner distances in signed bytes. Count both edges.
export const maxFrameSize = 128;

export function frameMaximum(min: number, original: unknown, fallback: number) {
  // Old projects can store limits as strings. Never coerce an arbitrary YAML section.
  const limit =
    typeof original === 'string' || typeof original === 'number'
      ? Number(original)
      : 0;
  const maximum =
    Number.isSafeInteger(limit) && limit > 0
      ? limit
      : Math.max(min + 10, fallback);
  return Math.min(maxFrameSize, Math.max(3, min, maximum));
}

export function exitSide(
  value: number | null,
  minimum: number,
  maximum: number
) {
  const min = Math.max(3, minimum);
  const max = Math.min(maxFrameSize, Math.floor(maximum));
  return {
    min,
    max,
    invalid:
      value !== null &&
      (!Number.isInteger(value) || value < min || value > max),
  };
}
