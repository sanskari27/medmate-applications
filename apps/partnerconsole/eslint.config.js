import js from "@eslint/js";
import eslintConfigPrettier from "eslint-config-prettier";
import boundaries from "eslint-plugin-boundaries";
import reactHooks from "eslint-plugin-react-hooks";
import reactRefresh from "eslint-plugin-react-refresh";
import globals from "globals";
import tseslint from "typescript-eslint";

export default tseslint.config(
  { ignores: ["dist", "coverage"] },
  {
    files: ["**/*.{ts,tsx}"],
    extends: [js.configs.recommended, ...tseslint.configs.recommended],
    languageOptions: {
      ecmaVersion: 2022,
      globals: globals.browser,
    },
    plugins: {
      boundaries,
      "react-hooks": reactHooks,
      "react-refresh": reactRefresh,
    },
    settings: {
      "boundaries/elements": [
        { type: "app", pattern: "src/main.tsx" },
        { type: "app", pattern: "src/App.tsx" },
        { type: "app", pattern: "src/providers/**" },
        { type: "screens", pattern: "src/screens/*", mode: "folder", capture: ["screen"] },
        { type: "components", pattern: "src/components/**" },
        { type: "store", pattern: "src/store/**" },
        { type: "services", pattern: "src/services/**" },
        { type: "routes", pattern: "src/routes/**" },
        { type: "libs", pattern: "src/libs/**" },
        { type: "config", pattern: "src/config/**" },
      ],
      "boundaries/include": ["src/**/*"],
    },
    rules: {
      ...reactHooks.configs.recommended.rules,
      "@typescript-eslint/no-unused-vars": [
        "error",
        {
          argsIgnorePattern: "^_",
          varsIgnorePattern: "^_",
          caughtErrorsIgnorePattern: "^_",
        },
      ],
      "react-hooks/static-components": "off",
      "react-hooks/use-memo": "off",
      "react-hooks/preserve-manual-memoization": "off",
      "react-hooks/incompatible-library": "off",
      "react-hooks/immutability": "off",
      "react-hooks/globals": "off",
      "react-hooks/refs": "off",
      "react-hooks/set-state-in-effect": "off",
      "react-hooks/error-boundaries": "off",
      "react-hooks/purity": "off",
      "react-hooks/set-state-in-render": "off",
      "react-hooks/unsupported-syntax": "off",
      "react-hooks/config": "off",
      "react-hooks/gating": "off",
      "react-refresh/only-export-components": ["warn", { allowConstantExport: true }],
      "boundaries/element-types": [
        "error",
        {
          default: "disallow",
          rules: [
            {
              from: "app",
              allow: [
                "app",
                "screens",
                "components",
                "store",
                "services",
                "routes",
                "libs",
                "config",
              ],
            },
            {
              from: "screens",
              allow: ["store", "components", "libs", ["screens", { screen: "${from.screen}" }]],
            },
            { from: "components", allow: ["components", "store", "libs"] },
            { from: "store", allow: ["store", "services", "libs"] },
            { from: "services", allow: ["services", "libs", "config"] },
            { from: "routes", allow: ["routes", "screens", "components", "store", "libs"] },
            { from: "libs", allow: ["libs", "config"] },
            { from: "config", allow: ["config", "libs"] },
          ],
        },
      ],
    },
  },
  eslintConfigPrettier,
  {
    files: ["**/*.{test,spec}.{ts,tsx}"],
    rules: {
      "boundaries/element-types": "off",
    },
  },
);
