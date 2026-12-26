import { cloudflarePagesAdapter } from "@qwik.dev/router/adapters/cloudflare-pages/vite";
import { extendConfig } from "@qwik.dev/router/vite";
import baseConfig from "../../vite.config";

export default extendConfig(baseConfig, () => {
  return {
    build: {
      ssr: true,
      rollupOptions: {
        input: ["src/entry.cloudflare-pages.tsx", "@qwik-router-config"],
      },
    },
    // Every page uses the session-aware layout. There are no routes to prerender.
    plugins: [cloudflarePagesAdapter({ ssg: null })],
  };
});
