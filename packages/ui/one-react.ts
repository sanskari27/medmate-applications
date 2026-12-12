import path from "node:path";

const entries: Record<string, string> = {
  react: "react/index.js",
  "react/jsx-runtime": "react/jsx-runtime.js",
  "react/jsx-dev-runtime": "react/jsx-dev-runtime.js",
  "react-dom": "react-dom/index.js",
  "react-dom/client": "react-dom/client.js",
};

/** One React for every app, even when a dependency is resolved beside this package. */
export function oneReact(appDir: string) {
  const modules = path.resolve(appDir, "node_modules");
  return {
    name: "one-react",
    enforce: "pre" as const,
    resolveId(source: string) {
      const file = entries[source];
      if (!file) return null;
      return path.resolve(modules, file);
    },
  };
}
