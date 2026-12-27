import { component$ } from '@qwik.dev/core';
import { routeLoader$ } from '@qwik.dev/router';
import type { Session } from '@auth/qwik';
import { getDB } from '../../../util/db';
import { PortalSearch } from '../components/PortalSearch';
import { queryLimit, searchPortals } from './query';

export const usePortalSearch = routeLoader$(async (event) => {
  const session = event.sharedMap.get('session') as Session | undefined;
  event.headers.set('Cache-Control', 'private, no-store');
  try {
    const result = await searchPortals(
      getDB(),
      event.url.searchParams,
      session?.user?.id
    );
    if (result) return { result };
    event.status(400);
    return {
      error: `Enter a portal name or creator of up to ${queryLimit} characters and search again.`,
    };
  } catch (error) {
    console.error('Portal search failed', error);
    event.status(503);
    return { error: 'Search is temporarily unavailable. Please try again.' };
  }
});

export default component$(() => {
  const search = usePortalSearch();
  const { result, error } = search.value;
  return (
    <section class="mx-auto flex min-h-svh max-w-3xl flex-col gap-6 p-6 pt-20">
      <a
        class="text-sm text-gray-400 underline hover:text-white"
        href="/portals/"
      >
        Back to community portals
      </a>
      <h1 class="text-3xl font-black tracking-tight text-gray-100">
        Search portals
      </h1>
      <PortalSearch query={result?.query} showAll={result?.showAll ?? false} />
      {error && (
        <p role="alert" class="text-red-400">
          {error}
        </p>
      )}
      {result && (
        <>
          {result.showAll && (
            <p class="text-sm text-gray-400">
              Showing all portals as an admin.
            </p>
          )}
          {!result.matches.length && (
            <p class="text-gray-400">No portals found for “{result.query}”.</p>
          )}
          <ul class="flex flex-col gap-3">
            {result.matches.map((portal) => (
              <li key={portal.id}>
                <a
                  class="lum-card flex items-center justify-between gap-4 p-4 transition-colors hover:bg-gray-900"
                  href={`/editor/?portal=${portal.id}`}
                >
                  <span class="min-w-0 break-words">
                    <strong class="block text-gray-200">{portal.name}</strong>
                    <span class="text-sm text-gray-400">
                      by {portal.creator || 'Unknown'}
                    </span>
                  </span>
                  {portal.public === 0 && (
                    <span class="text-xs text-gray-400">Private</span>
                  )}
                  <span class="shrink-0 text-sm font-semibold">
                    Open in Editor
                  </span>
                </a>
              </li>
            ))}
          </ul>
          <div class="flex flex-wrap gap-4">
            {result.first && (
              <a class="lum-btn" href={result.first}>
                First results
              </a>
            )}
            {result.next && (
              <a class="lum-btn" href={result.next}>
                Older results
              </a>
            )}
          </div>
        </>
      )}
    </section>
  );
});
