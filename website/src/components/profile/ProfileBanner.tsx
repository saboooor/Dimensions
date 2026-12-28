import { $, component$, useSignal } from '@qwik.dev/core';
import User from 'lucide-icons-qwik/icons/User';
import type { ProfileViewProps } from '../ProfileView';
import {
  avatarLimit,
  avatarTypes,
  avatarSizeError,
} from '~/routes/profile/avatar';
import Camera from 'lucide-icons-qwik/icons/Camera';
import Gamepad2 from 'lucide-icons-qwik/icons/Gamepad2';

type ProfileBannerProps = Pick<
  ProfileViewProps,
  'profileUser' | 'isSelf' | 'updateAvatarAction' | 'removeAvatarAction'
>;

function readAvatar(file: File) {
  return new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = reader.onabort = () =>
      reject(new Error('Could not read image'));
    reader.onload = () =>
      typeof reader.result === 'string'
        ? resolve(reader.result)
        : reject(new Error('Missing image'));
    reader.readAsDataURL(file);
  });
}

export const ProfileBanner = component$<ProfileBannerProps>(
  ({ profileUser, isSelf, updateAvatarAction, removeAvatarAction }) => {
    const busy = useSignal(false);
    const confirmRemove = useSignal(false);
    const status = useSignal<{ success: boolean; message: string }>();
    const changeAvatar = $(async (file: File | null) => {
      if (busy.value) return;
      busy.value = true;
      status.value = undefined;
      confirmRemove.value = false;
      try {
        if (file && file.size > avatarLimit) {
          status.value = { success: false, message: avatarSizeError };
          return;
        }
        let avatarData: string | undefined;
        if (file) {
          try {
            avatarData = await readAvatar(file);
            const image = new Image();
            image.src = avatarData;
            await image.decode();
          } catch {
            status.value = {
              success: false,
              message: 'Could not read this image. Try a different file.',
            };
            return;
          }
        }
        const { value } =
          avatarData === undefined
            ? await removeAvatarAction.submit({})
            : await updateAvatarAction.submit({ avatarData });
        status.value = {
          success: !!value.success,
          message: value.message ?? 'Choose a valid image.',
        };
      } catch {
        status.value = {
          success: false,
          message: 'Could not save your profile image. Please try again.',
        };
      } finally {
        busy.value = false;
      }
    });
    return (
      <div class="flex flex-col items-center gap-6 rounded-2xl border border-gray-900 bg-gray-900/40 p-6 shadow-xl sm:flex-row">
        <div class="flex h-24 w-24 shrink-0 items-center justify-center overflow-hidden rounded-full border-2 border-gray-800 bg-gray-950">
          {profileUser.profileImage ? (
            <img
              src={profileUser.profileImage}
              alt="Profile avatar"
              class="h-full w-full object-cover"
              width="96"
              height="96"
            />
          ) : (
            <User class="h-12 w-12 text-gray-500" aria-hidden="true" />
          )}
        </div>

        <div class="flex flex-1 flex-col gap-2 text-center sm:text-left">
          <h1 class="text-2xl font-black text-gray-100">
            {profileUser.username}
          </h1>
          <div class="flex flex-wrap items-center justify-center gap-2 sm:justify-start">
            <span class="border-gray-850 rounded-full border bg-gray-950 px-3 py-1 text-xs font-semibold text-gray-400">
              Rank: {profileUser.rank || 'Member'}
            </span>
            {(profileUser.minecraftLinked ??
              !!profileUser.minecraftAccount) && (
              <span class="flex items-center gap-1 rounded-full border border-emerald-900/30 bg-emerald-950/20 px-3 py-1 text-xs font-semibold text-emerald-400">
                <Gamepad2 class="h-4 w-4" />
                <span>Linked Minecraft</span>
              </span>
            )}
          </div>
          {isSelf && (
            <div
              aria-busy={busy.value}
              class="mt-1 flex flex-col items-center gap-2 sm:items-start"
            >
              <div class="flex flex-wrap items-center justify-center gap-2 sm:justify-start">
                <label class="lum-btn cursor-pointer text-xs focus-within:ring-2">
                  <Camera class="h-4 w-4" />
                  {profileUser.profileImage
                    ? 'Change picture'
                    : 'Upload picture'}
                  <input
                    type="file"
                    id="avatarUpload"
                    accept={avatarTypes.join(',')}
                    aria-describedby="avatar-hint"
                    class="sr-only"
                    disabled={busy.value}
                    onChange$={(_, input) => {
                      const file = input.files?.[0];
                      input.value = '';
                      if (file) return changeAvatar(file);
                    }}
                  />
                </label>
                {profileUser.profileImage &&
                  (confirmRemove.value ? (
                    <>
                      <button
                        type="button"
                        class="lum-btn text-xs text-red-400"
                        onClick$={() => changeAvatar(null)}
                      >
                        Confirm removal
                      </button>
                      <button
                        type="button"
                        class="lum-btn text-xs"
                        onClick$={() => (confirmRemove.value = false)}
                      >
                        Cancel
                      </button>
                    </>
                  ) : (
                    <button
                      type="button"
                      class="lum-btn text-xs text-red-400"
                      disabled={busy.value}
                      onClick$={() => (confirmRemove.value = true)}
                    >
                      Remove picture
                    </button>
                  ))}
              </div>
              <p id="avatar-hint" class="text-xs text-gray-400">
                PNG, JPEG, GIF or WebP up to 1 MiB
              </p>
              <p
                role="status"
                class={`text-xs empty:hidden ${status.value?.success === false ? 'text-red-400' : 'text-emerald-400'}`}
              >
                {busy.value ? 'Saving…' : status.value?.message}
              </p>
            </div>
          )}
        </div>
      </div>
    );
  }
);
