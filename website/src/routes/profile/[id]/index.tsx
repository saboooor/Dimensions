import { component$ } from '@qwik.dev/core';
import { routeLoader$, routeAction$, zod$, z } from '@qwik.dev/router';
import { eq } from 'drizzle-orm';
import { getDB, users } from '../../../util/db';
import { publicProfile } from '../publicProfile';
import { Session } from '@auth/qwik';
import { ProfileView } from '~/components/ProfileView';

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

/**
 * Action to update cosmetic preferences.
 */
export const useUpdateCosmeticsAction = routeAction$(
  async (formData, requestEvent) => {
    const { postIgnite, postDestroy, postUse, onTick } = formData;
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    const userId = session?.user?.id;
    if (!userId) return { success: false, message: 'Not authenticated.' };
    const db = getDB();

    const newCosmetics = {
      postIgnitePortal: postIgnite,
      postUsePortal: postUse,
      postDestroyPortal: postDestroy,
      onPortalTick: onTick,
    };

    try {
      await db
        .update(users)
        .set({ ingameCosmetics: JSON.stringify(newCosmetics) })
        .where(eq(users.id, userId));
      return {
        success: true,
        message: 'Successfully updated in-game cosmetics.',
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
    const db = getDB();

    const existing = await db.query.users.findFirst({
      where: eq(users.username, newUsername),
    });

    if (existing && existing.id !== userId) {
      return { success: false, message: 'Username is already taken.' };
    }

    try {
      await db
        .update(users)
        .set({ username: newUsername })
        .where(eq(users.id, userId));
      return { success: true, message: 'Username updated successfully.' };
    } catch (err) {
      console.error(err);
      return { success: false, message: 'Failed to update username.' };
    }
  },
  zod$({
    newUsername: z
      .string()
      .min(3)
      .max(32)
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
      profileUser={{
        ...data.profileUser,
        discordAccount: null,
        minecraftAccount: null,
        verifiedPaypal: null,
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
