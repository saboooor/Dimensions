import { expect } from 'vite-plus/test';
import { test } from '../../util/testing/database';
import { type AppDatabase, userPortals } from '../../util/db';
import { initialDesign } from './project';
import { saveDraft, SaveError } from './saveDraft';
import { parseProject, parsePortalId, savePortal } from './storage';

function draft() {
  return {
    ...initialDesign(null, 'garden'),
    particleLayers: [],
    particleFreq: 20,
    selectedParticleLayerId: null,
    addons: [{ name: 'Weather', enabled: false }],
  };
}

function asUser(db: AppDatabase, user: string) {
  return async (url: string, init: RequestInit) => {
    const query = new URL(url, 'https://example.test').searchParams;
    const source = parsePortalId(query.get('portal'));
    expect(init.method).toBe('POST');
    expect(init.signal?.aborted).toBe(false);
    const id = await savePortal(db, user, source!, init.body as FormData);
    return id ? Response.json({ id }) : new Response(null, { status: 409 });
  };
}

test('edits during a save stay local and the next save updates the same revision', async ({
  db,
}) => {
  const store = draft();
  const send = asUser(db, 'owner');
  const pending = saveDraft(store, null, { id: 0 }, undefined, send);
  store.portalID = 'new_name';
  store.addons[0].enabled = true;
  const result = await pending;
  expect(result.changed).toBe(true);
  expect(store.portalID).toBe('new_name');
  expect(await db.select().from(userPortals)).toMatchObject([
    { portalID: 'garden', data: result.original },
  ]);

  const second = await saveDraft(store, null, result, undefined, send);
  expect(second).toMatchObject({ id: result.id, changed: false });
  expect(await db.select().from(userPortals)).toMatchObject([
    { portalID: 'new_name', data: second.original },
  ]);
  expect(parseProject(second.original)?.addons).toEqual(['Weather']);
  await expect(saveDraft(store, null, result, undefined, send)).rejects.toThrow(
    /changed in another tab/
  );
});

test('a delayed copy can be updated without overwriting the public original', async ({
  db,
}) => {
  const store = draft();
  const source = { id: 1 };
  await db.insert(userPortals).values({
    maker: 'owner',
    portalID: 'original',
    data: '{"data":{}}',
    img: '',
    public: 1,
  });
  const copy = asUser(db, 'visitor');
  const owner = asUser(db, 'owner');
  await expect(
    saveDraft(store, null, source, undefined, owner)
  ).rejects.toThrow(SaveError);
  const pending = saveDraft(store, null, source, undefined, copy);
  store.width++;
  const first = await pending;
  expect(first).toMatchObject({ id: 2, changed: true });
  const second = await saveDraft(store, null, first, undefined, copy);
  expect(second).toMatchObject({ id: 2, changed: false });
  await expect(
    saveDraft(store, null, { id: 1, original: '{"data":{}}' }, undefined, copy)
  ).rejects.toThrow(SaveError);
  expect(
    await db.select().from(userPortals).orderBy(userPortals.id)
  ).toMatchObject([
    { maker: 'owner', portalID: 'original', public: 1, data: '{"data":{}}' },
    { maker: 'visitor', portalID: 'garden', public: 0, data: second.original },
  ]);
});

test('a bad response cannot switch the destination of an update', async () => {
  const store = draft();
  for (const id of [0, -1, '1', 2]) {
    await expect(
      saveDraft(store, null, { id: 1, original: 'saved' }, undefined, () =>
        Promise.resolve(Response.json({ id }))
      )
    ).rejects.toThrow(/Unexpected save response/);
  }
});
