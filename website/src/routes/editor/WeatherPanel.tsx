import { component$ } from '@qwik.dev/core';
import { ButtonContainer } from '~/components/Elements/ButtonContainer';
import { weatherNames, type WeatherSettings } from './addonSettings';

const labels = {
  clear: 'clear weather',
  rain: 'rain',
  thunder: 'thunderstorms',
};

export const WeatherPanel = component$<{ rule: WeatherSettings }>(
  ({ rule }) => (
    <section
      aria-labelledby="weather-title"
      class="lum-card flex flex-col gap-3 p-4"
    >
      <h2 id="weather-title" class="text-sm font-bold">
        Weather restrictions
      </h2>
      {rule ? (
        <>
          <p class="text-xs leading-relaxed text-gray-400">
            Select the conditions that should close the entrance. Rain and
            thunder are separate. Requires the{' '}
            <a
              href="/docs/addons/premium-addons/weather-addon/"
              target="_blank"
              class="underline"
              rel="noreferrer"
            >
              Weather add-on
            </a>
            .
          </p>
          <ButtonContainer
            role="group"
            aria-label="Close during"
            class="[&>button]:lum-btn-p-1! flex-wrap text-xs"
          >
            {weatherNames.map((name) => (
              <button
                key={name}
                type="button"
                aria-pressed={rule[name]}
                class={{ 'lum-grad-bg-blue!': rule[name], capitalize: true }}
                onClick$={() => {
                  rule[name] = !rule[name];
                }}
              >
                {name}
              </button>
            ))}
          </ButtonContainer>
          <p role="status" class="text-xs text-gray-300">
            {weatherNames.every((name) => rule[name]) ? (
              <span class="text-amber-300">
                Closed in every weather condition. Clear a selection to allow
                travel.
              </span>
            ) : weatherNames.some((name) => rule[name]) ? (
              'Open in ' +
              weatherNames
                .filter((name) => !rule[name])
                .map((name) => labels[name])
                .join(' or ') +
              '.'
            ) : (
              'Open in all weather.'
            )}
          </p>
          <label for="weather-deny" class="text-xs font-semibold">
            Weather denial message
          </label>
          <textarea
            id="weather-deny"
            class="lum-input min-h-16 w-full resize-y text-xs"
            value={rule.denyMessage}
            disabled={!rule.clear && !rule.rain && !rule.thunder}
            onInput$={(_, input) => {
              rule.denyMessage = input.value;
            }}
          />
        </>
      ) : (
        <p class="text-xs text-amber-300">
          Weather settings are preserved as imported. Check Addon.Weather in the
          original file.
        </p>
      )}
    </section>
  )
);
