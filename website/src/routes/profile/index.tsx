import { component$ } from '@qwik.dev/core';
import { routeLoader$, routeAction$, zod$, z } from '@qwik.dev/router';
import { eq } from 'drizzle-orm';
import { getDB, users } from '../../util/db';
import { Session } from '@auth/qwik';
import { ProfileView } from '~/components/ProfileView';
import { savePreferences } from '../../util/cosmetics';
import { changeUsername } from './username';
import { ownProfile } from './publicProfile';

/**
 * Loader to fetch logged-in user profile details, including ranks, badges, cosmetics access, and saved portals.
 */
export const useProfileLoader = routeLoader$(async (requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const userId = session?.user?.id;
  if (!userId) {
    throw requestEvent.redirect(302, '/login');
  }

  const profile = await ownProfile(getDB(), userId);
  if (!profile) throw requestEvent.redirect(302, '/login');
  return { ...profile, isSelf: true };
});

/**
 * Action to update profile avatar image as Base64.
 */
export const useUpdateAvatarAction = routeAction$(
  async (formData, requestEvent) => {
    const { avatarData } = formData;
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    const userId = session?.user?.id;
    if (!userId) return { success: false, message: 'Not authenticated.' };
    const db = getDB();

    if (!avatarData.startsWith('data:image/')) {
      return { success: false, message: 'Invalid image format.' };
    }

    try {
      await db
        .update(users)
        .set({ profileImage: avatarData })
        .where(eq(users.id, userId));
      return { success: true, message: 'Successfully updated profile image.' };
    } catch (err) {
      console.error(err);
      return { success: false, message: 'Failed to update profile image.' };
    }
  },
  zod$({
    avatarData: z.string().min(1),
  })
);

/**
 * Action to remove custom avatar (reverts to guest fallback).
 */
export const useRemoveAvatarAction = routeAction$(async (_, requestEvent) => {
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const userId = session?.user?.id;
  if (!userId) return { success: false, message: 'Not authenticated.' };
  const db = getDB();

  try {
    await db
      .update(users)
      .set({ profileImage: '' })
      .where(eq(users.id, userId));
    return { success: true, message: 'Successfully removed profile image.' };
  } catch (err) {
    console.error(err);
    return { success: false, message: 'Failed to remove profile image.' };
  }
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
