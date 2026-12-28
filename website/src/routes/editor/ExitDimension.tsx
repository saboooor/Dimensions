import { component$, type QRL } from '@qwik.dev/core';
import { Label, Toggle } from '@luminescent/ui-qwik';
import { EditorNumber } from './EditorNumber';

interface Props {
  side: 'width' | 'height';
  value: number | null;
  range: { min: number; max: number; invalid: boolean };
  onValue$: QRL<(value: number | null) => void>;
}

export const ExitDimension = component$<Props>(
  ({ side, value, range, onValue$ }) => {
    const id = 'exit-' + side;
    return (
      <div class="flex flex-col gap-2">
        <div class="flex items-center justify-between gap-2">
          <label
            for={id + '-fixed'}
            class="text-xs font-semibold text-gray-300"
          >
            Fixed exit {side}
          </label>
          <Toggle
            id={id + '-fixed'}
            checked={value !== null}
            onChange$={(_, input) => onValue$(input.checked ? range.min : null)}
          />
        </div>
        {value !== null && (
          <Label
            for={id}
            label={`Exit ${side} (${range.min}–${range.max} blocks)`}
          >
            <EditorNumber
              id={id}
              min={range.min}
              max={range.max}
              value={value}
              onValue$={onValue$}
            />
          </Label>
        )}
        {range.invalid && (
          <p class="text-xs text-amber-300">
            Use a whole number from {range.min} to {range.max} or turn off fixed{' '}
            {side}.
          </p>
        )}
      </div>
    );
  }
);
