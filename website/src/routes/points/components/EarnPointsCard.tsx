import { component$ } from '@qwik.dev/core';
import { Form } from '@qwik.dev/router';
import type { useToggleAdsAction, useClaimDailyAdsAction } from '../index';
import Gift from 'lucide-icons-qwik/icons/Gift';
import Tv from 'lucide-icons-qwik/icons/Tv';
import CalendarCheck from 'lucide-icons-qwik/icons/CalendarCheck';

interface EarnPointsCardProps {
  enabledAds: number;
  disableCost: number;
  hasClaimedToday: boolean;
  toggleAdsSig: ReturnType<typeof useToggleAdsAction>;
  claimAdsSig: ReturnType<typeof useClaimDailyAdsAction>;
}

export const EarnPointsCard = component$<EarnPointsCardProps>(
  ({ enabledAds, disableCost, hasClaimedToday, toggleAdsSig, claimAdsSig }) => {
    return (
      <div class="flex flex-col gap-4 rounded-2xl border border-gray-900 bg-gray-900/40 p-6 shadow-lg md:col-span-2">
        <h2 class="flex items-center gap-2 border-b border-gray-800/50 pb-2.5 font-bold text-gray-200">
          <Gift class="h-5 w-5 text-emerald-500" />
          <span>Earn Points</span>
        </h2>

        <div class="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div class="flex flex-col justify-between gap-2 rounded-xl border border-gray-900 bg-gray-950/40 p-4">
            <div>
              <h3 class="flex items-center gap-2 text-sm font-semibold text-gray-300">
                <Tv class="h-4 w-4 text-gray-500" />
                <span>Rewarded Ads</span>
              </h3>
              <p class="mt-1 text-[10px] leading-relaxed text-gray-500">
                Support the community by enabling ads while browsing. In
                exchange, claim 50 points once per UTC day.
              </p>
            </div>

            {enabledAds === 1 && (
              <p class="text-xs leading-relaxed text-gray-300">
                {disableCost > 0
                  ? `Disabling ads now deducts ${disableCost} points from your balance.`
                  : 'Disabling ads now costs 0 points.'}{' '}
                The first two times are free. Each later disable costs 50 more
                points, up to your balance.
              </p>
            )}
            <div class="flex items-center justify-between gap-2 pt-3">
              <span class="text-xs font-medium text-gray-400">
                Ads status:{' '}
                <span
                  class={enabledAds === 1 ? 'text-emerald-400' : 'text-red-400'}
                >
                  {enabledAds === 1 ? 'Enabled' : 'Disabled'}
                </span>
              </span>
              <Form action={toggleAdsSig}>
                <input type="hidden" name="enabled" value={enabledAds} />
                <input type="hidden" name="cost" value={disableCost} />
                <button
                  type="submit"
                  disabled={toggleAdsSig.isRunning || claimAdsSig.isRunning}
                  class="border-gray-850 rounded-md border bg-gray-900 px-3 py-1.5 text-[10px] font-bold text-gray-300 transition-all hover:bg-gray-800"
                >
                  {toggleAdsSig.isRunning
                    ? 'Saving…'
                    : enabledAds === 0
                      ? 'Enable Ads'
                      : disableCost > 0
                        ? `Disable for ${disableCost} points`
                        : 'Disable Ads'}
                </button>
              </Form>
            </div>
            {toggleAdsSig.value?.message && (
              <p
                role="status"
                class={
                  toggleAdsSig.value.success
                    ? 'text-xs text-emerald-300'
                    : 'text-xs text-red-400'
                }
              >
                {toggleAdsSig.value.message}
              </p>
            )}
          </div>

          <div class="flex flex-col justify-between gap-2 rounded-xl border border-gray-900 bg-gray-950/40 p-4">
            <div>
              <h3 class="flex items-center gap-2 text-sm font-semibold text-gray-300">
                <CalendarCheck class="h-4 w-4 text-emerald-500" />
                <span>Daily Ad Claim</span>
              </h3>
              <p class="mt-1 text-[10px] leading-relaxed text-gray-500">
                Claim your free daily points. Make sure ads are enabled to
                activate this reward.
              </p>
            </div>

            <Form action={claimAdsSig} class="pt-3">
              <button
                type="submit"
                disabled={
                  enabledAds === 0 ||
                  hasClaimedToday ||
                  claimAdsSig.isRunning ||
                  toggleAdsSig.isRunning
                }
                class="w-full rounded-lg bg-emerald-600 py-2 text-xs font-semibold text-white transition-colors hover:bg-emerald-500 disabled:bg-gray-800 disabled:text-gray-500"
              >
                {hasClaimedToday ? 'Already Claimed Today' : 'Claim 50 Points'}
              </button>
            </Form>
            {claimAdsSig.value?.message && (
              <p
                role="status"
                class={
                  claimAdsSig.value.success
                    ? 'text-xs text-emerald-300'
                    : 'text-xs text-red-400'
                }
              >
                {claimAdsSig.value.message}
              </p>
            )}
          </div>
        </div>
      </div>
    );
  }
);
