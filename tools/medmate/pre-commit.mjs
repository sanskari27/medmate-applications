import { execFileSync } from "node:child_process";
import { access, readFile, readdir } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { orderedGates, validateConfig } from "./config.mjs";

export function affectedAppNames(paths, dependents) {
  const names = new Set();
  for (const file of paths) {
    const parts = file.split("/");
    if (parts[0] === "apps" && parts[1]) names.add(parts[1]);
    if (parts[0] === "packages" && parts[1]) {
      for (const app of dependents[parts[1]] ?? []) names.add(app);
    }
  }
  return [...names].sort();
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

export function stagedPaths() {
  const output = execFileSync("git", ["diff", "--cached", "--name-only", "-z"], {
    encoding: "utf8",
  });
  return output.split("\0").filter(Boolean);
}

export async function runQualityGates(repoRoot, appNames, run) {
  for (const name of appNames) {
    const appDir = path.join(repoRoot, "apps", name);
    try {
      await access(appDir);
    } catch {
      continue;
    }
    const configPath = path.join(appDir, "medmate.json");
    const config = JSON.parse(await readFile(configPath, "utf8"));
    const errors = validateConfig(config, name);
    if (errors.length > 0) {
      throw new Error(`${configPath}:\n- ${errors.join("\n- ")}`);
    }
    for (const gate of orderedGates(config.qualityGates)) {
      console.log(`Running ${name}:${gate}`);
      run(name, gate);
    }
  }
}

function nxRun(repoRoot, name, gate) {
  execFileSync("nx", ["run", `${name}:${gate}`], {
    cwd: repoRoot,
    stdio: "inherit",
    env: {
      ...process.env,
      PATH: `${path.join(repoRoot, "node_modules", ".bin")}${path.delimiter}${process.env.PATH ?? ""}`,
    },
  });
}

async function main() {
  const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
  const apps = affectedAppNames(stagedPaths(), await packageDependents(repoRoot));
  if (apps.length === 0) {
    console.log("No app changes; skipping quality gates.");
    return;
  }
  await runQualityGates(repoRoot, apps, (name, gate) => nxRun(repoRoot, name, gate));
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().catch((error) => {
    console.error(error.message);
    process.exit(1);
  });
}
