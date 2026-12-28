import { $, component$, type QRL } from '@qwik.dev/core';
import { NumberInput } from '@luminescent/ui-qwik';
import { editorNumber, type NumberRange } from './numericInput';

interface Props extends NumberRange {
  id: string;
  value: number;
  onValue$: QRL<(value: number) => void>;
}

export const EditorNumber = component$<Props>(
  ({ id, min, max, step, value, onValue$ }) => {
    const update = $((event: Event, input: HTMLInputElement) => {
      const commit = event.type === 'change';
      const next = editorNumber(
        input.valueAsNumber,
        { min, max, step },
        commit
      );
      if (commit) input.value = String(next ?? value);
      if (next !== undefined && next !== value) return onValue$(next);
    });
    return (
      <NumberInput
        input
        id={id}
        min={min}
        max={max}
        step={step}
        value={value}
        onInput$={update}
        onChange$={update}
      />
    );
  }
);
