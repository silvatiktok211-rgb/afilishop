// @lovable.dev/vite-tanstack-config already includes the following — do NOT add them manually
// or the app will break with duplicate plugins:
//   - tanstackStart, viteReact, tailwindcss, tsConfigPaths, cloudflare (build-only),
//     componentTagger (dev-only), VITE_* env injection, @ path alias, React/TanStack dedupe,
//     error logger plugins, and sandbox detection (port/host/strictPort).
// You can pass additional config via defineConfig({ vite: { ... } }) if needed.
import { defineConfig } from "@lovable.dev/vite-tanstack-config";
import { mcpPlugin } from "@lovable.dev/mcp-js/stacks/tanstack/vite";

export default defineConfig({
  vite: {
    plugins: [mcpPlugin()],
    build: {
      rollupOptions: {
        output: {
          manualChunks(id) {
            const normalizedId = id.replace(/\\/g, "/");
            if (!normalizedId.includes("/node_modules/")) return undefined;

            if (
              /\/node_modules\/(react|react-dom|@tanstack\/react-router|@tanstack\/react-query)\//.test(
                normalizedId,
              )
            ) {
              return "vendor-react";
            }
            if (/\/node_modules\/(framer-motion|lucide-react|sonner)\//.test(normalizedId)) {
              return "vendor-ui";
            }
            if (normalizedId.includes("/node_modules/agora-rtc-sdk-ng/")) {
              return "vendor-live";
            }
            if (normalizedId.includes("/node_modules/recharts/")) {
              return "vendor-charts";
            }

            return undefined;
          },
        },
      },
    },
  },
});
