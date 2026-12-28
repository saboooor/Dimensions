import { component$ } from '@qwik.dev/core';
import { routeLoader$ } from '@qwik.dev/router';
import { getDB } from '../../../util/db';
import { publicProfile } from '../publicProfile';
import { Session } from '@auth/qwik';
import { ProfileView } from '~/components/ProfileView';
import {
  useUpdateCosmeticsAction,
  useUpdateAvatarAction,
  useRemoveAvatarAction,
  useChangeUsernameAction,
} from '../index';

export {
  useUpdateCosmeticsAction,
  useUpdateAvatarAction,
  useRemoveAvatarAction,
  useChangeUsernameAction,
};

/**
 * Loader to fetch profile details for a specific user ID.
 */
export const useProfileLoader = routeLoader$(async (requestEvent) => {
  const visitId = requestEvent.params.id;
  if (!visitId) {
    throw requestEvent.redirect(302, '/');
  }

  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const loggedInId = session?.user?.id;

  // Redirect to own profile route if the ID belongs to the logged-in user
  if (loggedInId && loggedInId === visitId) {
    throw requestEvent.redirect(302, '/profile');
  }

  const profile = await publicProfile(getDB(), visitId);
  if (!profile) throw requestEvent.redirect(302, '/');
  return profile;
});

export default component$(() => {
  const profileLoader = useProfileLoader();

  const updateAvatar = useUpdateAvatarAction();
  const removeAvatar = useRemoveAvatarAction();
  const updateCosmetics = useUpdateCosmeticsAction();
  const changeUsername = useChangeUsernameAction();

  const data = profileLoader.value;

  return (
    <ProfileView
      profileUser={{
        ...data.profileUser,
        discordAccount: null,
        minecraftAccount: null,
        paypalVerified: null,
      }}
      isSelf={false}
      earnedBadges={data.userBadges}
      portals={data.portals}
      availableCosmetics={[]}
      currentCosmetics={{
        postIgnitePortal: 'NOTHING',
        postUsePortal: 'NOTHING',
        postDestroyPortal: 'NOTHING',
        onPortalTick: 'NOTHING',
      }}
      updateAvatarAction={updateAvatar}
      removeAvatarAction={removeAvatar}
      updateCosmeticsAction={updateCosmetics}
      changeUsernameAction={changeUsername}
    />
  );
});
