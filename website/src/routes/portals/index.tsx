import { component$, useStore, $ } from '@qwik.dev/core';
import { routeLoader$, routeAction$, zod$, z } from '@qwik.dev/router';
import { eq } from 'drizzle-orm';
import { getDB, userPortals, users } from '../../util/db';
import { isAdmin } from '../../util/auth';
import { Session } from '@auth/qwik';
import { togglePortalLike } from './likes';
import Plus from 'lucide-icons-qwik/icons/Plus';
import Grid3x3 from 'lucide-icons-qwik/icons/Grid';
import { PortalSearch } from './components/PortalSearch';
import ChevronDown from 'lucide-icons-qwik/icons/ChevronDown';
import { Toggle } from '@luminescent/ui-qwik';
import { listPortalCards } from './cards';
import { createGallery, loadPortals } from './gallery';
import { PortalCard } from './components/PortalCard';

export interface PortalCardData extends Pick<
  typeof userPortals.$inferSelect,
  'id' | 'portalID' | 'maker' | 'img' | 'public'
> {
  creator: string;
  likesCount: number;
  isLiked: boolean;
}

/**
 * Loader to fetch the first page of portals on server load.
 */
export const useInitialPortalsLoader = routeLoader$(async (requestEvent) => {
  requestEvent.headers.set('Cache-Control', 'private, no-store');
  const session = requestEvent.sharedMap.get('session') as Session | undefined;
  const viewerId = session?.user?.id;

  try {
    const db = getDB();
    const [page, user] = await Promise.all([
      listPortalCards(db, 1, viewerId),
      viewerId
        ? db
            .select({ rank: users.rank })
            .from(users)
            .where(eq(users.id, viewerId))
            .get()
        : null,
    ]);
    return {
      ...page,
      isLoggedIn: !!viewerId,
      isAdmin: isAdmin(user),
      failed: false,
    };
  } catch (err) {
    console.error('Initial portals loader error:', err);
    requestEvent.status(503);
    return {
      portals: [],
      hasMore: false,
      isLoggedIn: false,
      isAdmin: false,
      failed: true,
    };
  }
});

/**
 * Action to handle liking/unliking a portal.
 */
export const useToggleLikeAction = routeAction$(
  async (formData, requestEvent) => {
    const { portalId } = formData;
    const session = requestEvent.sharedMap.get('session') as
      | Session
      | undefined;
    if (!session?.user?.id)
      return { success: false, message: 'Must be logged in.' };

    const db = getDB();

    try {
      const viewer = await db
        .select({ rank: users.rank })
        .from(users)
        .where(eq(users.id, session.user.id))
        .get();
      if (!viewer) return { success: false, message: 'Must be logged in.' };
      const result = await togglePortalLike(
        db,
        portalId,
        session.user.id,
        isAdmin(viewer)
      );
      if (!result) return { success: false, message: 'Portal not found.' };
      return { success: true, ...result };
    } catch (err) {
      console.error('Toggle like error:', err);
      return { success: false, message: 'Failed to update like.' };
    }
  },
  zod$({
    portalId: z.coerce.number(),
  })
);

export default component$(() => {
  const initialData = useInitialPortalsLoader();
  const toggleLikeAction = useToggleLikeAction();

  const state = useStore(() => createGallery(initialData.value));

  const handleLike = $(async (portalId: number) => {
    if (
      !initialData.value.isLoggedIn ||
      toggleLikeAction.isRunning ||
      state.pending === 'filter'
    )
      return;

    state.likeError = '';
    try {
      const { value } = await toggleLikeAction.submit({ portalId });
      const { isLiked, likesCount } = value;
      if (!value.success || isLiked === undefined || likesCount === undefined) {
        state.likeError = value.message || 'Failed to update like.';
        return;
      }
      state.portals = state.portals.map((portal) =>
        portal.id === portalId ? { ...portal, isLiked, likesCount } : portal
      );
    } catch {
      state.likeError = 'Failed to update like. Please try again.';
    }
  });

  return (
    <section
      class="relative flex min-h-svh flex-col overflow-hidden p-6 pt-20"
      style={{
        '--lum-border-radius': '1.5rem',
      }}
    >
      <div class="mx-auto flex w-full max-w-6xl flex-col gap-8">
        {/* Page Header */}
        <div class="flex flex-col justify-between gap-4 md:flex-row md:items-center">
          <div>
            <h1 class="text-3xl font-black tracking-tight text-gray-100">
              Community Portals
            </h1>
            <p class="mt-1 text-sm text-gray-400">
              Browse, search, and download portal configurations created by the
              community
            </p>
            <div class="mt-4">
              <PortalSearch showAll={state.showAll} />
            </div>
          </div>

          <div class="flex items-center gap-4">
            {initialData.value.isAdmin && (
              <Toggle
                checked={
                  state.pending === 'filter' ? !state.showAll : state.showAll
                }
                disabled={!!state.pending || toggleLikeAction.isRunning}
                onChange$={() => loadPortals(state, 'filter')}
                class="text-xs font-semibold text-gray-300"
              >
                Show All (Admin)
              </Toggle>
            )}

            <a
              href="/editor"
              class="flex items-center gap-2 rounded-xl bg-gray-600 px-4 py-2.5 text-xs font-bold text-white shadow-lg transition-colors hover:bg-gray-500"
            >
              <Plus class="h-4 w-4" />
              <span>Create Portal</span>
            </a>
          </div>
        </div>

        {state.likeError && (
          <p role="alert" class="text-sm text-red-400">
            {state.likeError}
          </p>
        )}

        {/* Portals Grid */}
        {initialData.value.failed ? (
          <p role="alert" class="text-sm text-red-400">
            Could not load the gallery.{' '}
            <a class="underline" href="/portals/">
              Try again
            </a>
          </p>
        ) : state.pending === 'filter' ? (
          <p role="status">Loading portals…</p>
        ) : state.portals.length === 0 ? (
          <div class="rounded-2xl border border-gray-900 bg-gray-950/40 p-12 text-center text-gray-500">
            <Grid3x3 class="mx-auto mb-3 h-10 w-10" />
            <p class="text-sm font-semibold">No portals found.</p>
          </div>
        ) : (
          <div class="grid grid-cols-1 gap-6 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4">
            {state.portals.map((portal) => (
              <PortalCard
                key={portal.id}
                portal={portal}
                isLoggedIn={initialData.value.isLoggedIn}
                likePending={toggleLikeAction.isRunning}
                onLike$={handleLike}
              />
            ))}
          </div>
        )}

        {/* Load More Button */}
        {state.error && (
          <p role="alert" class="text-sm text-red-400">
            {state.error}
          </p>
        )}
        {state.hasMore && state.pending !== 'filter' && (
          <div class="flex justify-center pt-4">
            <button
              onClick$={() => loadPortals(state, 'more')}
              disabled={!!state.pending}
              class="disabled:bg-gray-850 disabled:text-gray-650 flex items-center gap-2 rounded-xl bg-gray-600 px-6 py-2.5 text-sm font-semibold text-white shadow-md transition-all hover:bg-gray-500"
            >
              {state.pending === 'more' ? (
                <span>Loading...</span>
              ) : (
                <>
                  <span>Load More Portals</span>
                  <ChevronDown class="h-4 w-4" />
                </>
              )}
            </button>
          </div>
        )}
      </div>
    </section>
  );
});
