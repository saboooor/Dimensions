import type { PortalCardData } from './index';

type Page = { portals: PortalCardData[]; hasMore: boolean };
type GalleryAction = 'more' | 'filter';

export function createGallery({ portals, hasMore }: Page) {
  return {
    portals,
    hasMore,
    showAll: false,
    pending: null as GalleryAction | null,
    error: '',
    likeError: '',
  };
}

export async function loadPortals(
  state: ReturnType<typeof createGallery>,
  action: GalleryAction,
  send: (url: string, init: RequestInit) => Promise<Response> = fetch
) {
  if (state.pending || (action === 'more' && !state.hasMore)) return;
  const showAll = action === 'filter' ? !state.showAll : state.showAll;
  const params = new URLSearchParams({ showAll: String(showAll) });
  const last = state.portals.at(-1);
  if (action === 'more' && last) params.set('before', String(last.id));

  state.pending = action;
  state.error = '';
  try {
    const response = await send('/portals/api/?' + params.toString(), {
      signal: AbortSignal.timeout(30000),
    });
    if (!response.ok) throw new Error('Could not load portals');
    const data: ({ success: true } & Page) | { success: false } =
      await response.json();
    if (
      !data.success ||
      !Array.isArray(data.portals) ||
      typeof data.hasMore !== 'boolean'
    )
      throw new Error('Invalid portal page');

    // Commit the filter, cards and page boundary together. A failed request
    // leaves the previous list available, including its place in the gallery.
    state.portals =
      action === 'more' ? [...state.portals, ...data.portals] : data.portals;
    state.showAll = showAll;
    state.hasMore = data.hasMore;
    if (action === 'filter') state.likeError = '';
  } catch {
    state.error =
      action === 'more'
        ? 'Could not load more portals. Please try again.'
        : 'Could not change the filter. Your previous results are still shown.';
  } finally {
    state.pending = null;
  }
}
