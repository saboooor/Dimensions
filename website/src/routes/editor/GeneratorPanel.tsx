import { component$ } from '@qwik.dev/core';
import { Label, Toggle } from '@luminescent/ui-qwik';
import { ButtonContainer } from '~/components/Elements/ButtonContainer';
import {
  environments,
  generatorModes,
  validWorldSeed,
  type GeneratorSettings,
} from './addonSettings';

const labels = {
  none: 'Off',
  DEFAULT: 'Terrain',
  VOID: 'Void',
  NORMAL: 'Normal',
  NETHER: 'Nether',
  THE_END: 'The End',
};

export const GeneratorPanel = component$<{
  rule: GeneratorSettings;
  destination: string;
  enabled: boolean;
}>(({ rule, destination, enabled }) => (
  <section
    aria-labelledby="generator-title"
    class="lum-card flex flex-col gap-3 p-4"
  >
    <h2 id="generator-title" class="text-sm font-bold">
      Destination generator
    </h2>
    {rule ? (
      <>
        <ButtonContainer
          role="group"
          aria-labelledby="generator-title"
          class="[&>button]:lum-btn-p-1! flex-wrap text-xs"
        >
          {generatorModes.map((name) => (
            <button
              key={name}
              type="button"
              aria-pressed={name === rule.name}
              class={{ 'lum-grad-bg-blue!': name === rule.name }}
              onClick$={() => {
                rule.name = name;
              }}
            >
              {labels[name]}
            </button>
          ))}
        </ButtonContainer>
        <p class="text-xs leading-relaxed text-gray-400">
          Requires the{' '}
          <a
            class="underline"
            href="/docs/general-info/worlds-dimensions/#create-a-destination-with-custom-worlds"
            target="_blank"
            rel="noreferrer"
          >
            Custom Worlds add-on
          </a>
          .
          {rule.name === 'none'
            ? ' Leave off to use a world loaded by the server.'
            : ' A loaded world keeps its generator.'}
        </p>
        {rule.name !== 'none' && (
          <>
            <p role="status" class="text-xs break-words text-amber-300">
              {enabled
                ? 'Starting or reloading the server can create '
                : 'Enabling this portal and reloading can create '}
              <strong>{destination.trim() || 'the target world'}</strong>. Check
              Target Dimension in Settings before installing the file.
            </p>
            <span id="generator-env" class="text-xs font-semibold">
              Environment
            </span>
            <ButtonContainer
              role="group"
              aria-labelledby="generator-env"
              class="[&>button]:lum-btn-p-1! flex-wrap text-xs"
            >
              {environments.map((environment) => (
                <button
                  key={environment}
                  type="button"
                  aria-pressed={environment === rule.environment}
                  class={{
                    'lum-grad-bg-blue!': environment === rule.environment,
                  }}
                  onClick$={() => {
                    rule.environment = environment;
                  }}
                >
                  {labels[environment]}
                </button>
              ))}
            </ButtonContainer>
            <Label for="generator-seed" label="Seed (optional)">
              <input
                id="generator-seed"
                class="lum-input w-full"
                type="text"
                placeholder="Server chooses"
                value={rule.seed}
                aria-invalid={!!rule.seed.trim() && !validWorldSeed(rule.seed)}
                onInput$={(_, input) => {
                  rule.seed = input.value;
                }}
              />
            </Label>
            {rule.name === 'VOID' && (
              <>
                <div class="flex items-center justify-between gap-2">
                  <label for="spawn-platform" class="text-xs font-semibold">
                    Bedrock spawn platform
                  </label>
                  <Toggle
                    id="spawn-platform"
                    checked={rule.platform}
                    onChange$={(_, input) => {
                      rule.platform = input.checked;
                    }}
                  />
                </div>
                <p class="text-xs text-amber-300">
                  {rule.platform
                    ? 'The 3 × 3 floor appears only at world spawn in the new origin chunk.'
                    : 'This empty world has no floor at spawn.'}{' '}
                  Prepare a safe landing at the exit.
                </p>
              </>
            )}
          </>
        )}
      </>
    ) : (
      <p class="text-xs text-amber-300">
        Generator settings are preserved as imported. Check Addon.WorldGenerator
        in the original file.
      </p>
    )}
  </section>
));
