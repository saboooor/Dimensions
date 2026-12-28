import { component$ } from '@qwik.dev/core';
import { Toggle } from '@luminescent/ui-qwik';
import { ButtonContainer } from '~/components/Elements/ButtonContainer';
import type { EntityTravel } from './entityTravel';

export const EntityTravelPanel = component$<{ rule: EntityTravel | null }>(
  ({ rule }) => (
    <section
      class="lum-card flex flex-col gap-3 p-4"
      aria-labelledby="entity-travel"
    >
      <h2 id="entity-travel" class="text-sm font-bold">
        Non-player travel
      </h2>
      {rule ? (
        <>
          <ButtonContainer
            role="group"
            aria-labelledby="entity-travel"
            class="[&>button]:lum-btn-p-1! flex-wrap text-xs"
          >
            {(['default', 'allow', 'block'] as const).map((mode) => (
              <button
                type="button"
                key={mode}
                class={{
                  'lum-grad-bg-blue!': rule.mode === mode,
                  capitalize: true,
                }}
                aria-pressed={rule.mode === mode}
                onClick$={() => {
                  rule.mode = mode;
                }}
              >
                {mode === 'default' ? 'Server default' : mode}
              </button>
            ))}
          </ButtonContainer>
          <div class="flex items-center justify-between gap-2">
            <label class="text-xs font-semibold" for="include-mobs">
              Include mobs
            </label>
            <Toggle
              id="include-mobs"
              checked={rule.mobs}
              disabled={rule.mode === 'block'}
              onChange$={(_, input) => {
                rule.mobs = input.checked;
              }}
            />
          </div>
          <p class="text-xs leading-relaxed text-gray-400" role="status">
            {rule.mode === 'default'
              ? 'The server decides whether non-player entities can travel.'
              : rule.mode === 'block'
                ? 'Only players can travel through this portal.'
                : rule.mobs
                  ? 'Mobs and other entities can travel through this portal.'
                  : 'Items and other non-mob entities can travel. Mobs stay behind.'}
          </p>
        </>
      ) : (
        <p class="text-xs text-amber-300">
          Travel settings are preserved as imported. Check
          EnableEntitiesTeleport and EnableMobsTeleport under Options in the
          original file.
        </p>
      )}
    </section>
  )
);
