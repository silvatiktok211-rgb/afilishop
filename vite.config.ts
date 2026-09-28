import { defineConfig } from "vite";
import { cloudflare } from "@cloudflare/vite-plugin";
import { tanstackStart } from "@tanstack/react-start/plugin/vite";
import viteReact from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import tsconfigPaths from "vite-tsconfig-paths";
import { fileURLToPath } from "node:url";

export default defineConfig({
    resolve: { alias: { "@": fileURLToPath(new URL("./src", import.meta.url)) } },
    plugins: [cloudflare({ viteEnvironment: { name: "ssr" } }), tsconfigPaths(), tanstackStart(), viteReact(), tailwindcss()],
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
});
