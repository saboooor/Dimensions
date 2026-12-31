import { expect, test, vi } from 'vite-plus/test';
import { createGallery, loadPortals } from './gallery';

type Send = (url: string, init: RequestInit) => Promise<Response>;

const card = (id: number) => ({
  id,
  maker: 'creator',
  portalID: 'Gate ' + id,
  img: '',
  public: 1,
  creator: 'Builder',
  likesCount: 0,
  isLiked: false,
});
const gallery = () =>
  createGallery({ portals: [card(6), card(4)], hasMore: true });
const page = (id: number, hasMore = false) =>
  Response.json({ success: true, portals: [card(id)], hasMore });

test('retries a failed append from the same last visible card', async () => {
  const state = gallery();
  const send = vi
    .fn<Send>()
    .mockResolvedValueOnce(new Response(null, { status: 503 }))
    .mockResolvedValueOnce(page(3));
  await loadPortals(state, 'more', send);
  expect(state.error).toContain('load more');
  expect(state.pending).toBeNull();
  expect(state.portals).toEqual([card(6), card(4)]);
  expect(state.hasMore).toBe(true);
  await loadPortals(state, 'more', send);
  expect(state.portals).toEqual([card(6), card(4), card(3)]);
  expect(state.error).toBe('');
  expect(state.hasMore).toBe(false);
  await loadPortals(state, 'more', send);
  expect(send).toHaveBeenCalledTimes(2);
  for (const [url, init] of send.mock.calls) {
    expect(url).toBe('/portals/api/?showAll=false&before=4');
    expect(init.signal?.aborted).toBe(false);
  }
});

test('switching visibility replaces the gallery and never carries over a cursor', async () => {
  const state = gallery();
  const send = vi
    .fn<Send>()
    .mockResolvedValueOnce(page(10, true))
    .mockResolvedValueOnce(page(9))
    .mockResolvedValueOnce(page(6));
  await loadPortals(state, 'filter', send);
  expect(state.showAll).toBe(true);
  expect(state.portals).toEqual([card(10)]);
  await loadPortals(state, 'more', send);
  expect(state.portals).toEqual([card(10), card(9)]);
  await loadPortals(state, 'filter', send);
  expect(state.showAll).toBe(false);
  expect(state.portals).toEqual([card(6)]);
  expect(send.mock.calls.map(([url]) => url)).toEqual([
    '/portals/api/?showAll=true',
    '/portals/api/?showAll=true&before=10',
    '/portals/api/?showAll=false',
  ]);
});

test('failed visibility changes preserve all pages and the selected filter', async () => {
  const state = gallery();
  await loadPortals(state, 'filter', () => Promise.resolve(page(10, true)));
  await loadPortals(state, 'more', () => Promise.resolve(page(9)));
  for (const send of [
    () => Promise.resolve(Response.json({ success: false })),
    () => Promise.resolve(Response.json({ success: true })),
    () => Promise.resolve(new Response('not JSON')),
    () => Promise.reject(new Error('offline')),
  ]) {
    await loadPortals(state, 'filter', send);
    expect(state.showAll).toBe(true);
    expect(state.pending).toBeNull();
    expect(state.error).toContain('filter');
    expect(state.portals).toEqual([card(10), card(9)]);
    expect(state.hasMore).toBe(false);
  }
});

test.each(['more', 'filter'] as const)(
  'blocks competing loads during %s',
  async (action) => {
    const state = gallery();
    const send = vi.fn(() => Promise.resolve(page(2)));
    const active = loadPortals(state, action, send);
    expect(state.pending).toBe(action);
    const more = loadPortals(state, 'more', send);
    const toggle = loadPortals(state, 'filter', send);
    await Promise.all([active, more, toggle]);
    expect(send).toHaveBeenCalledTimes(1);
    expect(state.pending).toBeNull();
    expect(state.portals).toEqual(
      action === 'more' ? [card(6), card(4), card(2)] : [card(2)]
    );
  }
);
