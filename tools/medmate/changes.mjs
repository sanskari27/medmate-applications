import { readFile, readdir } from "node:fs/promises";
import path from "node:path";

const REBUILD_FILES = new Set([
  "package.json",
  "pnpm-lock.yaml",
  ".github/workflows/deploy.yml",
  "tools/medmate/deploy.mjs",
  "tools/medmate/dispatch.mjs",
  "tools/medmate/remote-deploy.sh",
]);

const CI_FILES = new Set([
  ".github/workflows/ci.yml",
  "tools/medmate/changes.mjs",
  "tools/medmate/cli.mjs",
]);

const GATE_RANK = new Map(
  ["integration", "unit", "build", "docker", "format", "typecheck", "lint"].map(
    (gate, index) => [gate, index],
  ),
);

export function changedAppNames(paths, allNames, dependents) {
  const known = new Set(allNames);
  const names = new Set();
  for (const file of paths) {
    const parts = file.split("/");
    if (parts[0] === "apps" && known.has(parts[1])) names.add(parts[1]);
    if (parts[0] === "packages" && parts[1]) {
      for (const app of dependents[parts[1]] ?? []) {
        if (known.has(app)) names.add(app);
      }
    }
  }
  return [...names].sort();
}

export function releaseAppNames(paths, allNames, dependents) {
  const all = [...allNames].sort();
  const rebuildAll = paths.some((file) => REBUILD_FILES.has(file));
  if (rebuildAll) return all;
  return changedAppNames(paths, all, dependents);
}

export function ciAppNames(paths, allNames, dependents) {
  if (paths.some((file) => CI_FILES.has(file))) return [...allNames].sort();
  return releaseAppNames(paths, allNames, dependents);
}

export function gatePairs(selected) {
  return selected
    .flatMap(({ name, gates }) => gates.map((gate) => ({ app: name, gate })))
    .sort(
      (a, b) =>
        (GATE_RANK.get(a.gate) ?? 99) - (GATE_RANK.get(b.gate) ?? 99) ||
        a.app.localeCompare(b.app),
    );
}

export async function packageDependents(repoRoot) {
  const appsDir = path.join(repoRoot, "apps");
  const dependents = {};
  let entries = [];
  try {
    entries = await readdir(appsDir, { withFileTypes: true });
  } catch (error) {
    if (error.code === "ENOENT") return dependents;
    throw error;
  }
  for (const entry of entries) {
    if (!entry.isDirectory()) continue;
    let text = "";
    try {
      text = await readFile(path.join(appsDir, entry.name, "package.json"), "utf8");
    } catch (error) {
      if (error.code === "ENOENT") continue;
      throw error;
    }
    for (const match of text.matchAll(/packages\/([A-Za-z0-9._-]+)/g)) {
      const dir = match[1];
      dependents[dir] ??= [];
      if (!dependents[dir].includes(entry.name)) dependents[dir].push(entry.name);
    }
  }
  return dependents;
}
