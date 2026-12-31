import assert from 'node:assert/strict';
import { sessions, userPortals, users, type AppDatabase } from '../src/util/db';
import { withLocalD1 } from '../src/util/testing/localD1';

// Verify the production SSR output without a browser, remote D1, or OAuth calls.
const entry = new URL('../server/entry.cloudflare-pages.js', import.meta.url);
const worker = (await import(entry.href)) as {
  fetch(request: Request, env: object, context: object): Promise<Response>;
};

function client(dimensions: Env['dimensions']) {
  const env = {
    AUTH_SECRET: crypto.randomUUID(),
    dimensions,
    ASSETS: { fetch: () => new Response(null, { status: 404 }) },
  };

  function get(path: string, sessionToken?: string) {
    return worker.fetch(
      new Request('http://localhost' + path, {
        headers: {
          accept: 'text/html',
          ...(sessionToken
            ? { cookie: 'authjs.session-token=' + sessionToken }
            : {}),
        },
      }),
      env,
      { waitUntil() {} }
    );
  }

  async function checkPage(
    path: string,
    expected: Record<string, number>,
    sessionToken?: string
  ) {
    const response = await get(path, sessionToken);
    assert.equal(response.status, 200, path);
    const html = new HTMLRewriter();
    const hits = new Map<string, number>();
    for (const selector of Object.keys(expected)) {
      html.on(selector, {
        element() {
          hits.set(selector, (hits.get(selector) ?? 0) + 1);
        },
      });
    }
    await html.transform(new Response(await response.text())).text();
    for (const [selector, count] of Object.entries(expected)) {
      assert.equal(hits.get(selector) ?? 0, count, path + ' ' + selector);
    }
  }

  return { get, checkPage };
}

type Client = ReturnType<typeof client>;

async function checkGuest({ get, checkPage }: Client) {
  // Qwik may serialize unused slot content in a hidden template. Matching
  // text alone would allow duplicate navigation and inaccessible controls.
  await checkPage('/editor/', {
    nav: 1,
    'header #portalID': 1,
    '[hidden] #portalID': 0,
    'header button[aria-label="Undo"][disabled]': 1,
    'header button[aria-label="Redo"][disabled]': 1,
    'header button[aria-label="Download portal YAML"]': 1,
    'header button[aria-label="Preview YAML"]': 1,
    'header a[href="/docs/addons/what-are-addons/"]': 1,
    '[hidden] header button': 0,
    '#viewport': 1,
    '#frame-blocks button[aria-pressed]': 24,
    '#portal-blocks button[aria-pressed]': 24,
    '#frame-blocks button[aria-pressed="true"][aria-label="Obsidian"]': 1,
    '#portal-blocks button[aria-pressed="true"][aria-label="Nether Portal"]': 1,
    'label[for="frame-blocks-search"]': 1,
    'label[for="portal-blocks-search"]': 1,
  });

  await checkPage('/editor/?tab=particles', {
    '#export-particles': 1,
    '#particleFreq': 1,
    '#particle-x': 1,
    '#particle-y': 1,
    '#particle-z': 1,
    '#particleFloat': 1,
    '#particleRotate': 0,
    '[aria-label="Particle type"] button': 3,
    '[aria-label="Particle type"] button[aria-pressed="true"]': 1,
    '#portalWidth': 0,
    '[aria-label="Editor section"] button[aria-pressed="true"]': 1,
  });
  await checkPage('/editor/?tab=settings', {
    '#targetDimension': 1,
    '#lightLevel': 1,
    '#portalEnabled': 1,
    '#include-mobs': 1,
    '[role="group"][aria-labelledby="entity-travel"] button': 3,
    '[role="group"][aria-labelledby="entity-travel"] button[aria-pressed="true"]': 1,
  });
  await checkPage('/editor/?tab=addons', {
    '#portal-orientation': 1,
    '[role="group"][aria-labelledby="generator-title"] button': 3,
    '[aria-labelledby="generator-title"] button[aria-pressed="true"]': 1,
    '#generator-seed': 0,
    '#permission-node': 1,
    'label[for="permission-node"]': 1,
    'textarea#permission-deny[disabled]': 1,
    'input#daylight-start[min="0"][max="24000"][value="0"]': 1,
    'input#daylight-stop[min="0"][max="24000"][value="0"]': 1,
    'textarea#daylight-deny[disabled]': 1,
    '[aria-label="Close during"] button[aria-pressed="false"]': 3,
    'textarea#weather-deny[disabled]': 1,
    'textarea#message-on-use': 1,
    'label[for="message-on-use"]': 1,
    '#addon-Permissions': 1,
    '#addon-HorizontalPortals': 1,
  });
  await checkPage('/editor/?tab=unknown', {
    '#portalWidth': 1,
    '#export-particles': 0,
  });

  const points = await get('/points/');
  assert.equal(points.status, 302);
  const login = points.headers.get('location');
  assert.equal(login, '/login/?next=points');
  await checkPage(login, {
    'main form[method="post"][action="/auth/signin/discord"]': 1,
    'main input[name="callbackUrl"][value="/points/"]': 1,
  });
}

async function checkPrivateDesign({ get, checkPage }: Client, db: AppDatabase) {
  const expires = new Date(Date.now() + 3600000);
  for (const id of ['owner', 'viewer']) {
    await db
      .insert(users)
      .values({ id, name: id, username: id, email: id + '@example.org' });
    await db
      .insert(sessions)
      .values({ userId: id, sessionToken: 'test-' + id, expires });
  }
  const seed = '9223372036854775807';
  const data = JSON.stringify({
    data: {
      Enable: false,
      'World.Name': 'sky',
      Addon: {
        Permission: { Node: 'dimensions.private.sky' },
        WorldGenerator: {
          Name: 'VOID',
          Environment: 'NETHER',
          Seed: seed,
          SpawnPlatform: true,
        },
      },
    },
    particleLayers: [],
    particleFreq: 4,
    addons: [],
  });
  await db.insert(userPortals).values({
    id: 1,
    maker: 'owner',
    portalID: 'SkyGate',
    data,
    img: '',
    public: 0,
  });
  const path = '/editor/?portal=1&tab=addons';
  await checkPage(
    path,
    {
      '#portalID[value="SkyGate"]': 1,
      '#permission-node[value="dimensions.private.sky"]': 1,
      [`#generator-seed[value="${seed}"]`]: 1,
      '#spawn-platform[checked]': 1,
    },
    'test-owner'
  );
  for (const token of [undefined, 'test-viewer']) {
    const response = await get(path, token);
    assert.equal(response.status, 302);
    assert.equal(response.headers.get('location'), '/editor/');
    assert.doesNotMatch(
      await response.text(),
      /SkyGate|dimensions\.private\.sky/
    );
  }
  const saved = await db.query.userPortals.findFirst();
  assert.equal(saved?.data, data);
  assert.equal(saved.public, 0);
}

async function checkGallery({ get, checkPage }: Client, db: AppDatabase) {
  // The private portal from checkPrivateDesign precedes the two public cards.
  await db.insert(userPortals).values(
    [2, 3].map((id) => ({
      id,
      maker: 'owner',
      portalID: 'Gate' + id,
      data: '{}',
      img: '',
      public: 1,
    }))
  );
  await checkPage('/portals/', {
    'a[href="/editor/?portal=1"]': 0,
    'a[href="/editor/?portal=2"]': 1,
    'a[href="/editor/?portal=3"]': 1,
  });
  for (const token of [undefined, 'test-viewer', 'test-owner']) {
    const response = await get('/portals/api/?before=3&showAll=true', token);
    assert.equal(response.status, 200);
    assert.match(response.headers.get('cache-control') ?? '', /no-store/);
    const page: { portals: { id: number }[]; hasMore: boolean } =
      await response.json();
    assert.deepEqual(
      page.portals.map((card) => card.id),
      token === 'test-owner' ? [2, 1] : [2]
    );
    assert.equal(page.hasMore, false);
  }
  assert.equal((await get('/portals/api/?page=1')).status, 200);
  assert.equal((await get('/portals/api/?page=1&before=3')).status, 400);
}

await withLocalD1('worker', async (db, binding) => {
  const app = client(binding);
  await checkGuest(app);
  await checkPrivateDesign(app, db);
  await checkGallery(app, db);
});
console.log(
  'Guest sign-in, editor controls, private designs and gallery checks passed.'
);
// Qwik keeps its scheduling channel open after the final request.
process.exit(0);
