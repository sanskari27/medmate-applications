import path from "node:path";
import { oneReact } from "../../packages/ui/one-react.ts";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

export default defineConfig({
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
    setupFiles: ["./test-setup.ts"],
    include: ["src/**/*.test.ts", "src/**/*.test.tsx", "src/**/*.spec.ts", "src/**/*.spec.tsx"],
    server: {
      deps: {
        inline: ["@medmate/ui", /@radix-ui\//],
      },
    },
    coverage: {
      provider: "v8",
      include: ["src/**/*.{ts,tsx}"],
      exclude: ["src/**/*.{test,spec}.{ts,tsx}", "src/**/*.d.ts"],
      thresholds: {
        statements: 100,
        branches: 100,
        functions: 100,
        lines: 100,
      },
    },
  },
  ssr: {
    noExternal: ["@medmate/ui", /@radix-ui\//],
  },
  server: {
    host: "127.0.0.1",
    port: 3205,
    proxy: {
      "/auth": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
      },
      "/pharmacy-applications": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
      },
      "/pharmacies": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
        bypass(req) {
          const accept = req.headers.accept ?? "";
          if (accept.includes("text/html")) return "/index.html";
        },
      },
      "/pharmacy-owners": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
      },
      "/pharmacy-insights": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
      },
      "/staff": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
      },
      "/support": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
        ws: true,
        bypass(req) {
          const accept = req.headers.accept ?? "";
          if (accept.includes("text/html")) return "/index.html";
        },
      },
      "/team-chat": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
        ws: true,
        bypass(req) {
          const accept = req.headers.accept ?? "";
          if (accept.includes("text/html")) return "/index.html";
        },
      },
      "/api": {
        target: "http://127.0.0.1:8082",
        changeOrigin: true,
      },
    },
  },
  build: {
    manifest: true,
    emptyOutDir: true,
  },
});
