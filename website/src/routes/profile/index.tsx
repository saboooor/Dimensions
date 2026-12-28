import { component$ } from '@qwik.dev/core';
import { routeLoader$, routeAction$, zod$, z } from '@qwik.dev/router';
import { eq } from 'drizzle-orm';
import { getDB, users } from '../../util/db';
import { Session } from '@auth/qwik';
import { ProfileView } from '~/components/ProfileView';
import { savePreferences } from '../../util/cosmetics';
import { avatarError } from './avatar';
import { changeUsername } from './username';
import { ownProfile } from './publicProfile';

/**
 * Loader to fetch logged-in user profile details, including ranks, badges, cosmetics access, and saved portals.
 */
export const useProfileLoader = routeLoader$(async (requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const userId = session?.user?.id;
  if (!userId) {
    throw requestEvent.redirect(302, '/login/');
  }

  const profile = await ownProfile(getDB(), userId);
  if (!profile) throw requestEvent.redirect(302, '/login/?expired=1');
  return { ...profile, isSelf: true };
});

async function setAvatar(userId: string | undefined, image: string | null) {
  if (!userId) return { success: false, message: 'Not authenticated.' };
  if (image !== null) {
    const error = avatarError(image);
    if (error) return { success: false, message: error };
  }
  try {
    const [updated] = await getDB()
      .update(users)
      .set({ profileImage: image ?? '' })
      .where(eq(users.id, userId))
      .returning({ id: users.id });
    if (!updated)
      return { success: false, message: 'Account no longer available.' };
    return {
      success: true,
      message: image ? 'Profile image updated.' : 'Profile image removed.',
    };
  } catch {
    return {
      success: false,
      message: 'Could not save your profile image. Please try again.',
    };
  }
}

export const useUpdateAvatarAction = routeAction$(
  async ({ avatarData }, requestEvent) => {
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    return setAvatar(session?.user?.id, avatarData);
  },
  zod$({ avatarData: z.string() })
);

export const useRemoveAvatarAction = routeAction$(async (_, requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  return setAvatar(session?.user?.id, null);
});

export const useUpdateCosmeticsAction = routeAction$(
  async (formData, event) => {
    const session = event.sharedMap.get('session') as Session | undefined;
    const userId = session?.user?.id;
    if (!userId) return { success: false, message: 'Not authenticated.' };
    try {
      const saved = await savePreferences(getDB(), userId, {
        postIgnitePortal: formData.postIgnite,
        postUsePortal: formData.postUse,
        postDestroyPortal: formData.postDestroy,
        onPortalTick: formData.onTick,
      });
      return saved
        ? { success: true, message: 'Successfully updated in-game cosmetics.' }
        : {
            success: false,
            message:
              'Check your linked account and choose an available effect for each event.',
          };
    } catch (err) {
      console.error(err);
      return { success: false, message: 'Failed to update cosmetic settings.' };
    }
  },
  zod$({
    postIgnite: z.string().default('NOTHING'),
    postDestroy: z.string().default('NOTHING'),
    postUse: z.string().default('NOTHING'),
    onTick: z.string().default('NOTHING'),
  })
);

/**
 * Action to change username.
 */
export const useChangeUsernameAction = routeAction$(
  async (formData, requestEvent) => {
    const { newUsername } = formData;
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    const userId = session?.user?.id;
    if (!userId) return { success: false, message: 'Not authenticated.' };

    try {
      return (await changeUsername(getDB(), userId, newUsername))
        ? { success: true, message: 'Username updated successfully.' }
        : {
            success: false,
            message:
              'Username unavailable. Choose another name or refresh your profile.',
          };
    } catch (err) {
      console.error(err);
      return { success: false, message: 'Failed to update username.' };
    }
  },
  zod$({
    newUsername: z
      .string()
      .trim()
      .min(3, 'Enter at least 3 characters.')
      .max(32, 'Enter no more than 32 characters.')
      .regex(
        /^[a-zA-Z0-9_]+$/,
        'Username can only contain letters, numbers, and underscores'
      ),
  })
);

export default component$(() => {
  const profileLoader = useProfileLoader();
  const updateAvatar = useUpdateAvatarAction();
  const removeAvatar = useRemoveAvatarAction();
  const updateCosmetics = useUpdateCosmeticsAction();
  const changeUsername = useChangeUsernameAction();

  const data = profileLoader.value;

  return (
    <ProfileView
      profileUser={data.profileUser}
      isSelf={data.isSelf}
      earnedBadges={data.userBadges}
      portals={data.portals}
      availableCosmetics={data.availableCosmetics}
      currentCosmetics={data.userPreferences}
      updateAvatarAction={updateAvatar}
      removeAvatarAction={removeAvatar}
      updateCosmeticsAction={updateCosmetics}
      changeUsernameAction={changeUsername}
    />
  );
});
