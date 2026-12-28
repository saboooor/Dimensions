export interface NumberRange {
  min: number;
  max: number;
  step?: number;
}

// An intermediate value such as the first digit of 12 may be below the
// minimum. Let the user finish typing before correcting the field.
export function editorNumber(
  value: number,
  range: NumberRange,
  commit: boolean
) {
  if (!Number.isFinite(value)) return;
  const integer = (range.step ?? 1) === 1;
  const bounded = Math.min(
    range.max,
    Math.max(range.min, integer ? Math.round(value) : value)
  );
  return commit || value === bounded ? bounded : undefined;
}
