import { useLocation } from '@qwik.dev/router';
import { linkNotice } from '~/routes/profile/linkNotice';
import type { Badge } from '~/util/db';
import type { PortalSummary } from '~/routes/profile/publicProfile';
import { component$, useSignal } from '@qwik.dev/core';
import { ProfileBanner } from './profile/ProfileBanner';
import { OverviewTab } from './profile/OverviewTab';
import { SettingsTab } from './profile/SettingsTab';
import { LinkedAccountsTab } from './profile/LinkedAccountsTab';
import { SavedPortalsTab } from './profile/SavedPortalsTab';
import { CosmeticsTab } from './profile/CosmeticsTab';
import type { Choice, Preferences } from '~/util/cosmetics';
import type {
  useUpdateCosmeticsAction,
  useUpdateAvatarAction,
  useRemoveAvatarAction,
  useChangeUsernameAction,
} from '~/routes/profile/index';

export interface ProfileViewProps {
  profileUser: {
    id: string;
    username: string | null;
    rank: string | null;
    discordAccount: string | null;
    minecraftAccount: string | null;
    minecraftLinked?: boolean;
    paypalVerified: boolean | null;
    profileImage: string | null;
  };
  isSelf: boolean;
  earnedBadges: Badge[];
  portals: PortalSummary[];
  availableCosmetics: Choice[];
  currentCosmetics: Preferences;
  updateAvatarAction: ReturnType<typeof useUpdateAvatarAction>;
  removeAvatarAction: ReturnType<typeof useRemoveAvatarAction>;
  updateCosmeticsAction: ReturnType<typeof useUpdateCosmeticsAction>;
  changeUsernameAction: ReturnType<typeof useChangeUsernameAction>;
}

export const ProfileView = component$<ProfileViewProps>(
  ({
    profileUser,
    isSelf,
    earnedBadges,
    portals,
    availableCosmetics,
    currentCosmetics,
    updateAvatarAction,
    removeAvatarAction,
    updateCosmeticsAction,
    changeUsernameAction,
  }) => {
    const location = useLocation();
    const notice = isSelf
      ? linkNotice(location.url.searchParams, profileUser)
      : null;
    const activeTab = useSignal(
      isSelf && changeUsernameAction.value
        ? 'settings'
        : notice
          ? 'links'
          : 'overview'
    );

    const tabButtonClass = (tab: string) =>
      `px-4 py-2 border-b-2 text-sm font-semibold whitespace-nowrap focus:outline-none transition-colors ${
        activeTab.value === tab
          ? 'border-gray-500 text-gray-500'
          : 'border-transparent text-gray-400 hover:text-gray-200'
      }`;

    return (
      <section
        class="relative flex min-h-svh flex-col overflow-hidden p-6 pt-20"
        style={{
          '--lum-border-radius': '1.5rem',
        }}
      >
        <div class="mx-auto flex w-full max-w-4xl flex-col gap-8">
          <ProfileBanner
            profileUser={profileUser}
            isSelf={isSelf}
            updateAvatarAction={updateAvatarAction}
            removeAvatarAction={removeAvatarAction}
          />

          {/* Navigation Tabs */}
          <div class="no-scrollbar flex gap-2 overflow-x-auto border-b border-gray-900">
            <button
              onClick$={() => (activeTab.value = 'overview')}
              class={tabButtonClass('overview')}
            >
              Overview
            </button>
            {isSelf && (
              <>
                <button
                  onClick$={() => (activeTab.value = 'settings')}
                  class={tabButtonClass('settings')}
                >
                  Settings
                </button>
                <button
                  onClick$={() => (activeTab.value = 'links')}
                  class={tabButtonClass('links')}
                >
                  Linked Accounts
                </button>
              </>
            )}
            <button
              onClick$={() => (activeTab.value = 'portals')}
              class={tabButtonClass('portals')}
            >
              Saved Portals ({portals.length})
            </button>
            {isSelf && (
              <button
                onClick$={() => (activeTab.value = 'cosmetics')}
                class={tabButtonClass('cosmetics')}
              >
                In-Game Cosmetics
              </button>
            )}
          </div>

          {/* Tab Panes */}
          <div class="min-h-[200px]">
            {activeTab.value === 'overview' && (
              <OverviewTab earnedBadges={earnedBadges} />
            )}

            {activeTab.value === 'settings' && isSelf && (
              <SettingsTab
                currentUsername={profileUser.username}
                changeUsernameAction={changeUsernameAction}
              />
            )}

            {activeTab.value === 'links' && isSelf && (
              <>
                {notice && (
                  <p
                    role="status"
                    class={`mb-4 text-sm ${notice.success ? 'text-emerald-400' : 'text-red-400'}`}
                  >
                    {notice.message}
                  </p>
                )}
                <LinkedAccountsTab
                  discordAccount={profileUser.discordAccount}
                  minecraftAccount={profileUser.minecraftAccount}
                  paypalVerified={profileUser.paypalVerified}
                />
              </>
            )}

            {activeTab.value === 'portals' && (
              <SavedPortalsTab portals={portals} />
            )}

            {activeTab.value === 'cosmetics' && isSelf && (
              <CosmeticsTab
                minecraftAccount={profileUser.minecraftAccount}
                availableCosmetics={availableCosmetics}
                currentCosmetics={currentCosmetics}
                updateCosmeticsAction={updateCosmeticsAction}
              />
            )}
          </div>
        </div>
      </section>
    );
  }
);
