import path from "node:path";
import { oneReact } from "../../packages/ui/one-react.ts";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [oneReact(import.meta.dirname), react(), tailwindcss()],
  resolve: {
    alias: {
      react: path.resolve(import.meta.dirname, "node_modules/react"),
      "react-dom": path.resolve(import.meta.dirname, "node_modules/react-dom"),
    },
    dedupe: ["react", "react-dom"],
  },
  optimizeDeps: {
    exclude: ["@medmate/ui"],
  },
  server: {
    port: 3206,
    proxy: {
      "/auth": {
        target: "http://127.0.0.1:8081",
        changeOrigin: true,
      },
    },
  },
});
