// The plugin stores corner distances in signed bytes. Count both edges.
export const maxFrameSize = 128;

export function frameMaximum(min: number, original: unknown, fallback: number) {
  return Math.max(
    3,
    min,
    Number(original) || Math.min(maxFrameSize, Math.max(min + 10, fallback))
  );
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
