# Dimensions website

The [portal editor](src/routes/editor/), [guides](src/routes/docs/), portal gallery and account tools run on Qwik and Cloudflare Workers. The [plugin](../README.md) builds independently with Gradle.

## Run locally

Use Vite+ (`vp`), Node.js 23.11 or newer and Bun. The [package manifest](package.json) selects Bun 1.3.14. Run these commands from the repository root.

```sh
cd website
vp install --frozen-lockfile
vp exec wrangler d1 migrations apply dimensions --local
vp run prebuild
vp run dev
```

Open the URL printed by the dev server. The editor works without an account. To test saving a design without connecting external services, use **Save file** and **Open file** for a local project, or run the Worker checks below.

`prebuild` generates the editor manifests and copies block and item textures into `public/editor/Images/`. It uses the local `Minecraft-default-assets` texture tree when available and falls back to the installed Minecraft assets. Run it again after changing the source textures. The production build includes this step.

## Local configuration

Start with [the variable names in .env.example](.env.example). Keep local values in an ignored `.env` file and production secrets in the Worker environment. Never commit credentials.

| Capability | Configuration |
| --- | --- |
| Sessions and Discord sign-in | Provide a stable `AUTH_SECRET`, `AUTH_DISCORD_ID` and `AUTH_DISCORD_SECRET`. The temporary secret used when none is configured lasts only for one Worker instance. |
| Separate Discord linking callback | Set `DISCORD_REDIRECT_URI` to the registered `/linkDiscord/` callback for that environment. |
| PayPal Supporter verification | Requires `PAYPAL_CLIENT_ID` and `PAYPAL_CLIENT_SECRET`. Leave both unset for local development. Tests use simulated responses. For orders, the site checks [completed captures](https://developer.paypal.com/api/orders/v2/definitions/order_status/) before granting Supporter. |
| Remote Drizzle administration | [drizzle.config.ts](drizzle.config.ts) reads `CLOUDFLARE_ACCOUNT_ID`, `CLOUDFLARE_DATABASE_ID` and `CLOUDFLARE_D1_TOKEN`. Local Wrangler migrations and tests work without these. |

## Verify a change

Run these commands inside `website/`.

```sh
vp check
vp run build.types
vp run lint
vp run fmt.check
vp run drizzle:check
vp test run
vp run build
vp run test.worker
```

The database tests use Miniflare with fresh local D1 instances and the checked-in migrations. Run `test.worker` after the build. It loads the production server entry, checks guest navigation and editor controls, and verifies private portal access with two local accounts. It needs no browser, OAuth login or remote database.

## Data and deployment

- [wrangler.jsonc](wrangler.jsonc) names the `dimensions` Worker, its D1 binding `dimensions` and its static asset binding `ASSETS`. The Worker entry is `dist/_worker.js`.
- Keep [drizzle/schema.ts](drizzle/schema.ts) in sync with [drizzle/migrations/](drizzle/migrations/). After schema edits, use `vp run drizzle:generate`, review the SQL and metadata, then apply and test locally. The install hook also runs schema generation and Wrangler type generation.
- Before deploying, check which migrations are pending on the target database. The `0003_minecraft_uuid` and `0004_portal_maker` indexes speed up player and creator lookups. The local migration command affects only the local database.
- For Cloudflare Workers Builds, connect the `dimensions` Worker to `saboooor/Dimensions` on `main`. Set the root directory to `website`, build with `bun run build` and deploy with `bun run deploy`. The deploy command publishes the Worker. For a packaging check without publishing, run `vp exec wrangler deploy --dry-run` after the build.
