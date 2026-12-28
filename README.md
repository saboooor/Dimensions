# Dimensions3
 Spigot page: https://www.spigotmc.org/resources/dimensions-custom-portals.83982/
 
 [Documentation](https://dimensions.luminescent.dev/docs/) · [Portal editor](https://dimensions.luminescent.dev/editor/) · [API setup](https://dimensions.luminescent.dev/docs/dimensions-api/setting-up/)
 
 The source code for the free addons can be found here: https://github.com/xXastaspastaXx/Dimensions-3-Free-Addons

## Website

The [Dimensions website](website/) includes the documentation and portal editor.

In the editor, use **Save file** to keep a local `.dimensions.json` project with your portal settings, add-ons and particle layers. **Open file** restores a draft without signing in or updating a saved portal. Use **Undo** to restore the previous draft. Project files can be up to 1 MiB. Use **Download** for the server's YAML configuration.

You can also open a server portal from `plugins/Dimensions/Portals` with **Open file**. Choose a single `.yml` or `.yaml` document containing `Portal.Frame.Material`, without aliases or merged keys. The editor supports minimum widths from 2 to 20 and heights from 3 to 20. Check **Settings → Enable Portal on Server** before downloading. Both bundled examples start disabled.

YAML keeps the portal settings and particle pack links. It omits comments, formatting and editable particle layers. Keep a copy of the original. For legacy `gate.yaml`, the plugin uses `gate.yaml` as the ID, so downloading produces `gate.yaml.yml`. Replace the old file to avoid loading the same ID twice.

For the Particles add-on, open **Particles** and choose **Download portal and pack (.zip)** to repeat a snapshot of the preview. See the [installation steps](website/src/routes/docs/addons/premium-addons/particles-addon/index.md#particles-editor) for the two linked YAML files.

The website builds separately from the Gradle projects. Use Bun and Node.js 23.11 or newer.

```sh
cd website
bun install --frozen-lockfile
bun run dev
```

For local credentials, copy [website/.env.example](website/.env.example) to
`website/.env` and fill in the values you need. Keep this file private.

Purchase verification requires both `PAYPAL_CLIENT_ID` and `PAYPAL_CLIENT_SECRET`. Leave them unset to keep linking unavailable during local development. Tests use simulated PayPal responses. For orders, the website checks [completed captures](https://developer.paypal.com/api/orders/v2/definitions/order_status/) before granting Supporter.

For Cloudflare Workers Builds, connect the `dimensions` Worker to
`saboooor/Dimensions` on `main`. Set the root directory to `website`, the build
command to `bun run build`, and the deploy command to `bun run deploy`.
