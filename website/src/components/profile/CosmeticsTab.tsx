import { component$ } from '@qwik.dev/core';
import { Form } from '@qwik.dev/router';
import Info from 'lucide-icons-qwik/icons/Info';
import type { Choice, Preferences } from '~/util/cosmetics';
import type { useUpdateCosmeticsAction } from '~/routes/profile/index';

interface CosmeticsTabProps {
  minecraftAccount: string | null;
  availableCosmetics: Choice[];
  currentCosmetics: Preferences;
  updateCosmeticsAction: ReturnType<typeof useUpdateCosmeticsAction>;
}

const slots = [
  ['postIgnite', 'postIgnitePortal', 'ignite', 'On Portal Ignite'],
  ['postDestroy', 'postDestroyPortal', 'destroy', 'On Portal Destroy'],
  ['postUse', 'postUsePortal', 'use', 'On Portal Use'],
  ['onTick', 'onPortalTick', 'tick', 'Portal effect'],
] as const;

export const CosmeticsTab = component$<CosmeticsTabProps>(
  ({
    minecraftAccount,
    availableCosmetics,
    currentCosmetics,
    updateCosmeticsAction,
  }) => {
    return (
      <div class="animate-in fade-in flex flex-col gap-6 rounded-2xl border border-gray-900 bg-gray-900/30 p-6 duration-200">
        <div>
          <h2 class="text-sm font-bold tracking-wider text-gray-500 uppercase">
            In-game Cosmetics
          </h2>
          <p class="mt-1 text-[10px] text-gray-500">
            Configure the particle effects and cosmetics displayed when you
            interact with portals in-game.
          </p>
        </div>

        {!minecraftAccount ? (
          <p class="flex items-center gap-2 text-sm text-gray-500 italic">
            <Info class="h-4 w-4 text-gray-500" />
            <span>
              You need to link your Minecraft account first to customize in-game
              cosmetics.
            </span>
          </p>
        ) : (
          <div>
            {updateCosmeticsAction.value && (
              <div
                role="status"
                class={`mb-4 rounded-lg border p-3 text-xs ${
                  updateCosmeticsAction.value.success
                    ? 'border-emerald-900/50 bg-emerald-950/40 text-emerald-400'
                    : 'border-red-900/50 bg-red-950/40 text-red-400'
                }`}
              >
                {updateCosmeticsAction.value.message}
              </div>
            )}

            <Form
              action={updateCosmeticsAction}
              class="flex max-w-md flex-col gap-4"
            >
              {slots.map(([field, key, event, label]) => (
                <div key={field}>
                  <label for={field} class="mb-1.5 block text-xs text-gray-400">
                    {label}
                  </label>
                  <select
                    id={field}
                    name={field}
                    value={currentCosmetics[key]}
                    class="border-gray-850 block w-full rounded-lg border border-gray-900 bg-gray-950 px-3.5 py-2 text-sm text-gray-300 focus:border-gray-500 focus:outline-none"
                  >
                    <option value="NOTHING">NOTHING</option>
                    {availableCosmetics
                      .filter((c) => c.used.includes(event))
                      .map((c) => (
                        <option key={c.name} value={c.name}>
                          {c.name}
                        </option>
                      ))}
                  </select>
                </div>
              ))}
              <button
                type="submit"
                disabled={updateCosmeticsAction.isRunning}
                class="rounded-lg bg-gray-600 px-4 py-2 text-xs font-bold text-white transition-colors hover:bg-gray-500"
              >
                {updateCosmeticsAction.isRunning
                  ? 'Saving…'
                  : 'Save Preferences'}
              </button>
            </Form>
          </div>
        )}
      </div>
    );
  }
);
