import { claimAdPoints, pointsSummary, toggleAds } from './adPoints';
import { component$ } from '@qwik.dev/core';
import {
  routeAction$,
  routeLoader$,
  zod$,
  z,
  type DocumentHead,
} from '@qwik.dev/router';
import { eq, desc } from 'drizzle-orm';
import { redeemPoints } from './redeemPoints';
import Coins from 'lucide-icons-qwik/icons/Coins';
import {
  getDB,
  subscriptionCoupons,
  claimRewards,
  claimRequests,
} from '../../util/db';
import { Session } from '@auth/qwik';
import { claimReward } from './claimReward';

/**
 * Loader to fetch points data, available rewards, and user's claim history.
 */
export const usePointsLoader = routeLoader$(async (requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  if (!session?.user?.id) {
    throw requestEvent.redirect(302, '/login');
  }

  const db = getDB();

  const user = await pointsSummary(db, session.user.id);

  if (!user) {
    throw requestEvent.redirect(302, '/logout');
  }

  // Fetch all claimable rewards
  const rewards = await db.query.claimRewards.findMany({
    orderBy: [desc(claimRewards.type)],
  });

  // Fetch user's claim requests history
  const history = await db.query.claimRequests.findMany({
    where: eq(claimRequests.user, session?.user?.id),
    orderBy: [desc(claimRequests.id)],
  });

  return { user, rewards, history };
});

/**
 * Action to redeem points promo codes.
 */
export const useRedeemCodeAction = routeAction$(
  async (formData, requestEvent) => {
    const { code } = formData;
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    if (!session?.user?.id)
      return { success: false, message: 'Not logged in.' };
    const db = getDB();

    try {
      const coupon = await db
        .select()
        .from(subscriptionCoupons)
        .where(eq(subscriptionCoupons.coupon, code))
        .get();
      return await redeemPoints(db, session.user.id, coupon);
    } catch (err) {
      console.error('Redeem coupon error:', err);
      return {
        success: false,
        message: 'Failed to redeem code. Please try again later.',
      };
    }
  },
  zod$({
    code: z.string().min(1, 'Enter a valid code'),
  })
);

/**
 * Action to toggle rewarded ads on/off.
 */
export const useToggleAdsAction = routeAction$(
  async ({ enabled, cost }, requestEvent) => {
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    if (!session?.user?.id)
      return { success: false, message: 'Not logged in.' };
    try {
      return await toggleAds(getDB(), session.user.id, {
        enabled: Number(enabled),
        cost: Number(cost),
      });
    } catch (err) {
      console.error('Toggle ads error:', err);
      return { success: false, message: 'Failed to update ad settings.' };
    }
  },
  zod$({
    enabled: z.enum(['0', '1']),
    cost: z.string().regex(/^\d+$/).max(16),
  })
);

/**
 * Action to claim daily rewarded ad points.
 */
export const useClaimDailyAdsAction = routeAction$(async (_, requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  if (!session?.user?.id) return { success: false, message: 'Not logged in.' };
  try {
    const today = new Date().toISOString().split('T')[0];
    return await claimAdPoints(getDB(), session.user.id, today);
  } catch (err) {
    console.error('Claim ad points error:', err);
    return { success: false, message: 'Failed to claim points.' };
  }
});

/**
 * Action to claim a reward using points.
 */
export const useClaimRewardAction = routeAction$(
  async (formData, requestEvent) => {
    const { rewardCode, input } = formData;
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    if (!session?.user?.id)
      return { success: false, message: 'Not logged in.' };
    const db = getDB();

    const reward = await db.query.claimRewards.findFirst({
      where: eq(claimRewards.code, rewardCode),
    });

    if (!reward) {
      return { success: false, message: 'Invalid reward.' };
    }

    if (reward.inputPrompt && !input) {
      return { success: false, message: 'Required input fields are missing.' };
    }

    try {
      const claimed = await claimReward(
        db,
        session.user.id,
        reward,
        input || ''
      );
      if (!claimed) {
        return {
          success: false,
          message: 'Not enough points to claim this reward.',
        };
      }

      return {
        success: true,
        message: `Successfully claimed: ${reward.name}! ${
          reward.requiresReview === 0
            ? 'Your coupon has been generated below.'
            : 'Request is pending administrator review.'
        }`,
      };
    } catch (err) {
      console.error('Claim reward error:', err);
      return {
        success: false,
        message: 'Something went wrong while claiming reward.',
      };
    }
  },
  zod$({
    rewardCode: z.string().min(1),
    input: z.string().optional(),
  })
);

import { RedeemCodeCard } from './components/RedeemCodeCard';
import { EarnPointsCard } from './components/EarnPointsCard';
import { RewardsCatalog } from './components/RewardsCatalog';
import { ClaimHistoryTable } from './components/ClaimHistoryTable';

export default component$(() => {
  const loaderSig = usePointsLoader();
  const redeemSig = useRedeemCodeAction();
  const toggleAdsSig = useToggleAdsAction();
  const claimAdsSig = useClaimDailyAdsAction();
  const claimRewardSig = useClaimRewardAction();

  const user = loaderSig.value.user;
  const rewards = loaderSig.value.rewards;
  const history = loaderSig.value.history;

  const todayStr = new Date().toISOString().split('T')[0];
  const hasClaimedToday = user.lastAdClaim === todayStr;

  return (
    <section
      class="relative flex min-h-svh flex-col overflow-hidden p-6 pt-20"
      style={{
        '--lum-border-radius': '1.5rem',
      }}
    >
      <div class="mx-auto flex w-full max-w-5xl flex-col gap-8">
        {/* Page Title */}
        <div class="flex items-center justify-between">
          <div>
            <h1 class="flex items-center gap-2 text-2xl font-bold text-gray-100">
              <Coins class="h-6 w-6 text-gray-300" />
              <span>Points Dashboard</span>
            </h1>
            <p class="text-xs text-gray-500">
              Redeem codes, view rewarded ads, and spend your points on perks
            </p>
          </div>
          <div class="rounded-2xl border border-gray-800 bg-gray-900 px-5 py-2.5 text-right">
            <p class="text-[10px] font-semibold tracking-wider text-gray-500 uppercase">
              Your Balance
            </p>
            <p class="text-2xl font-black text-gray-300">
              {Number(user.points).toLocaleString()}{' '}
              <span class="text-xs font-semibold">pts</span>
            </p>
          </div>
        </div>

        <div class="grid grid-cols-1 gap-6 md:grid-cols-3">
          <RedeemCodeCard redeemSig={redeemSig} />
          <EarnPointsCard
            enabledAds={user.enabledAds}
            disableCost={user.disableCost}
            hasClaimedToday={hasClaimedToday}
            toggleAdsSig={toggleAdsSig}
            claimAdsSig={claimAdsSig}
          />
        </div>

        <RewardsCatalog
          rewards={rewards}
          userPoints={user.points}
          claimRewardSig={claimRewardSig}
        />

        <ClaimHistoryTable history={history} />
      </div>
    </section>
  );
});

export const head: DocumentHead = {
  title: 'Dimensions - Points & Rewards',
  meta: [
    {
      name: 'description',
      content:
        'Redeem codes, view rewarded ads to earn points, and claim premium in-game cosmetic rewards or subscription extensions.',
    },
  ],
};
