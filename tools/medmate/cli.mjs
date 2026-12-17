import { parseArgs } from "node:util";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { writeFileSync } from "node:fs";
import { addApp } from "./add.mjs";
import { ciAppNames, gatePairs, packageDependents, releaseAppNames } from "./changes.mjs";
import { GATES, KINDS, orderedGates } from "./config.mjs";
import { deploy, loadApps, runtimePlan } from "./deploy.mjs";
import { parseEnvBundle, writeEnvFiles } from "./env.mjs";
import { readFile } from "node:fs/promises";

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const [command, ...rest] = process.argv.slice(2);

try {
  if (command === "add") {
    const { values } = parseArgs({
      args: rest,
      options: {
        name: { type: "string" },
        kind: { type: "string" },
        domain: { type: "string" },
        port: { type: "string" },
        database: { type: "string" },
        gates: { type: "string" },
      },
      strict: true,
    });
    const missing = ["name", "kind", "domain", "port", "database", "gates"].filter(
      (key) => values[key] === undefined,
    );
    if (missing.length > 0) {
      throw new Error(
        `Missing --${missing.join(", --")}\nKinds: ${KINDS.join(", ")}\nGates: ${GATES.join(", ")}, or none`,
      );
    }
    await addApp(values);
  } else if (command === "deploy") {
    await deploy(repoRoot);
  } else if (command === "release-apps") {
    const text = await readStdin();
    const paths = text.split("\n").map((line) => line.trim()).filter(Boolean);
    const apps = await loadApps(repoRoot);
    const names = releaseAppNames(
      paths,
      apps.map((app) => app.config.name),
      await packageDependents(repoRoot),
    );
    process.stdout.write(`${JSON.stringify(names)}\n`);
  } else if (command === "ci-pairs") {
    const paths = (await readStdin()).split("\n").map((line) => line.trim()).filter(Boolean);
    const apps = await loadApps(repoRoot);
    const names = ciAppNames(
      paths,
      apps.map((app) => app.config.name),
      await packageDependents(repoRoot),
    );
    const selected = apps
      .filter((app) => names.includes(app.config.name))
      .map((app) => ({
        name: app.config.name,
        gates: orderedGates(app.config.qualityGates),
      }));
    process.stdout.write(`${JSON.stringify(gatePairs(selected))}\n`);
  } else if (command === "gates") {
    const name = rest[0];
    const config = JSON.parse(await readFile(path.join(repoRoot, "apps", name, "medmate.json"), "utf8"));
    for (const gate of orderedGates(config.qualityGates)) console.log(gate);
  } else if (command === "build-plan") {
    const plan = await runtimePlan(repoRoot, rest[0]);
    process.stdout.write(`${JSON.stringify(plan)}\n`);
  } else if (command === "vite-env") {
    const lines = viteLines(process.env.MEDMATE_APP_ENVS ?? "", rest[0]);
    const file = process.env.MEDMATE_VITE_ARGS;
    if (!file) throw new Error("MEDMATE_VITE_ARGS is required");
    for (const line of lines) {
      process.stdout.write(`::add-mask::${line.slice(line.indexOf("=") + 1)}\n`);
    }
    writeFileSync(file, lines.length === 0 ? "" : `${lines.join("\n")}\n`, { mode: 0o600 });
  } else if (command === "payload") {
    const body = {
      sha: process.env.MEDMATE_SHA ?? "",
      runId: process.env.MEDMATE_RUN_ID ?? "",
      rollback: process.env.MEDMATE_ROLLBACK === "1",
      apps: (process.env.MEDMATE_APPS ?? "").split(",").map((name) => name.trim()).filter(Boolean),
      imagePrefix: process.env.MEDMATE_IMAGE_PREFIX ?? "",
      ghcrUser: process.env.MEDMATE_GHCR_USER ?? "",
      ghcrToken: process.env.MEDMATE_GHCR_TOKEN ?? "",
      envs: process.env.MEDMATE_APP_ENVS ?? "",
    };
    process.stdout.write(JSON.stringify(body));
  } else if (command === "load-env") {
    const text = rest[0] ? await readFile(rest[0], "utf8") : await readStdin();
    const apps = parseEnvBundle(text);
    await writeEnvFiles(repoRoot, apps);
    console.log(`Wrote ${apps.size} env file${apps.size === 1 ? "" : "s"}`);
  } else {
    console.log(`Usage:
  pnpm medmate add --name <name> --kind <kind> --domain <host> --port <port> --database <true|false> --gates <format,lint,typecheck,unit,integration,build,docker|none>
  pnpm medmate deploy
  pnpm medmate load-env [file]`);
    process.exit(command ? 1 : 0);
  }
} catch (error) {
  console.error(error.message);
  process.exit(1);
}

function viteLines(bundle, app) {
  if (!bundle.trim()) return [];
  return (parseEnvBundle(bundle).get(app) ?? []).filter((line) => line.startsWith("VITE_"));
}

async function readStdin() {
  const chunks = [];
  for await (const chunk of process.stdin) chunks.push(chunk);
  return Buffer.concat(chunks).toString("utf8");
}
