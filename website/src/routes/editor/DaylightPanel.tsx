import { component$ } from '@qwik.dev/core';
import { Label } from '@luminescent/ui-qwik';
import type { DaylightSettings } from './addonSettings';
import { EditorNumber } from './EditorNumber';

export const DaylightPanel = component$<{ rule: DaylightSettings }>(
  ({ rule }) => (
    <section
      class="lum-card flex flex-col gap-3 p-4"
      aria-labelledby="daylight-title"
    >
      <div class="flex flex-wrap items-center justify-between gap-2">
        <h2 id="daylight-title" class="text-sm font-bold">
          World time
        </h2>
        {rule && (
          <button
            type="button"
            class="lum-btn lum-btn-p-1 text-xs"
            disabled={rule.start === rule.stop}
            onClick$={() => {
              rule.start = 0;
              rule.stop = 0;
            }}
          >
            Always open
          </button>
        )}
      </div>
      {rule ? (
        <>
          <p class="text-xs leading-relaxed text-gray-400">
            Use the{' '}
            <a
              href="/docs/addons/premium-addons/daylightsensor-addon/"
              class="underline"
              target="_blank"
              rel="noreferrer"
            >
              Daylight sensor add-on
            </a>{' '}
            to limit ignition and use by the entrance world's clock. Both
            endpoints count.
          </p>
          {(['start', 'stop'] as const).map((key) => (
            <Label
              key={key}
              for={'daylight-' + key}
              label={key === 'start' ? 'Start tick' : 'End tick'}
            >
              <EditorNumber
                id={'daylight-' + key}
                min={0}
                max={24000}
                value={rule[key]}
                onValue$={(value) => {
                  rule[key] = value;
                }}
              />
            </Label>
          ))}
          <p role="status" class="text-xs text-gray-300">
            {rule.start === rule.stop
              ? 'Equal ticks allow travel at any time.'
              : rule.start > rule.stop
                ? 'This window continues through tick zero of the next day.'
                : 'This window opens and closes on the same day.'}
          </p>
          <label for="daylight-deny" class="text-xs font-semibold">
            Outside-hours message
          </label>
          <textarea
            id="daylight-deny"
            class="lum-input min-h-16 w-full resize-y text-xs"
            value={rule.denyMessage}
            disabled={rule.start === rule.stop}
            onInput$={(_, input) => {
              rule.denyMessage = input.value;
            }}
          />
        </>
      ) : (
        <p class="text-xs text-amber-300">
          World time is preserved as imported. Check Addon.DayLightSensor in the
          original file.
        </p>
      )}
    </section>
  )
);
