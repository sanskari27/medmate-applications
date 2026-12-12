import path from "node:path";
import { oneReact } from "../../packages/ui/one-react.ts";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { loadEnv } from "vite";
import { defineConfig } from "vitest/config";

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, import.meta.dirname, "");
  const apiTarget = env.MEDMATE_DEV_API || "http://127.0.0.1:8080";

  return {
    plugins: [oneReact(import.meta.dirname), react(), tailwindcss()],
    resolve: {
      alias: {
        "@": path.resolve(import.meta.dirname, "src"),
        react: path.resolve(import.meta.dirname, "node_modules/react"),
        "react-dom": path.resolve(import.meta.dirname, "node_modules/react-dom"),
      },
      dedupe: ["react", "react-dom"],
    },
    test: {
      environment: "jsdom",
      include: ["src/**/*.test.ts", "src/**/*.test.tsx", "src/**/*.spec.ts", "src/**/*.spec.tsx"],
      server: {
        deps: {
          inline: ["@medmate/ui", /@radix-ui\//],
        },
      },
    },
    ssr: {
      noExternal: ["@medmate/ui", /@radix-ui\//],
    },
    server: {
      port: 3204,
      proxy: {
        "/auth": {
          target: apiTarget,
          changeOrigin: true,
          secure: true,
        },
        "/pharmacy": {
          target: apiTarget,
          changeOrigin: true,
          secure: true,
          bypass(req) {
            if (req.url?.startsWith("/pharmacy-pin")) return req.url;
          },
        },
        "/pharmacies": {
          target: apiTarget,
          changeOrigin: true,
          secure: true,
        },
        "/support": {
          target: apiTarget,
          changeOrigin: true,
          secure: true,
          ws: true,
          bypass(req) {
            const accept = req.headers.accept ?? "";
            if (accept.includes("text/html")) return "/index.html";
          },
        },
      },
    },
    build: {
      manifest: true,
      emptyOutDir: true,
    },
  };
});
