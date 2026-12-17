import { spawn } from "node:child_process";
import { copyFile, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import path from "node:path";

function shouldTakeDeploy(incoming, desired) {
  if (!/^[0-9]+$/.test(String(incoming ?? ""))) return false;
  if (!desired) return true;
  return BigInt(incoming) >= BigInt(desired);
}

const stateDir = process.env.MEDMATE_STATE_DIR ?? path.join(process.env.HOME, ".medmate-deploy");
const repoRoot = process.env.MEDMATE_REPO ?? "/home/medmate/medmate-applications";
const NAME = /^[a-z][a-z0-9_]{1,30}$/;

const payload = JSON.parse(await readStdin());
const sha = String(payload.sha ?? "");
const runId = String(payload.runId ?? "");
const rollback = payload.rollback === true;
const apps = Array.isArray(payload.apps) ? payload.apps.map(String) : [];
const imagePrefix = String(payload.imagePrefix ?? "");
const ghcrUser = String(payload.ghcrUser ?? "");
const ghcrToken = String(payload.ghcrToken ?? "");
const envs = String(payload.envs ?? "");

if (!/^[0-9]+$/.test(runId)) throw new Error("run id must be digits");
if (!rollback && !/^[0-9a-f]{40}$/.test(sha)) throw new Error("sha must be 40 hex characters");
if (apps.some((name) => !NAME.test(name))) throw new Error("app name rejected");
if (!rollback && !/^ghcr\.io\/[a-z0-9._-]+\/[a-z0-9._-]+$/.test(imagePrefix)) {
  throw new Error("image prefix rejected");
}

await mkdir(stateDir, { recursive: true, mode: 0o700 });
const desiredPath = path.join(stateDir, "desired");
let desired = "";
try {
  desired = (await readFile(desiredPath, "utf8")).trim();
} catch (error) {
  if (error.code !== "ENOENT") throw error;
}
if (!shouldTakeDeploy(runId, desired)) {
  console.log(`Skipping deploy ${runId}; desired run is ${desired}`);
  process.exit(0);
}
await writeFile(desiredPath, `${runId}\n`, { mode: 0o600 });

let loggedIn = false;
try {
  if (ghcrToken) {
    await run("docker", ["login", "ghcr.io", "-u", ghcrUser, "--password-stdin"], ghcrToken);
    loggedIn = true;
  }
  if (!rollback) {
    await run("git", ["fetch", "--no-tags", "origin", sha], "", { cwd: repoRoot });
    await run("git", ["checkout", "-f", "--detach", sha], "", { cwd: repoRoot });
  }
  if (envs.trim()) {
    const envFile = path.join(stateDir, "envs");
    await writeFile(envFile, envs.endsWith("\n") ? envs : `${envs}\n`, { mode: 0o600 });
    try {
      await run("node", ["tools/medmate/cli.mjs", "load-env", envFile], "", { cwd: repoRoot });
    } finally {
      await rm(envFile, { force: true });
    }
  }
  await run("node", ["tools/medmate/cli.mjs", "deploy"], "", {
    cwd: repoRoot,
    env: {
      ...process.env,
      MEDMATE_SHA: sha,
      MEDMATE_RUN_ID: runId,
      MEDMATE_IMAGE_PREFIX: imagePrefix,
      MEDMATE_APPS: apps.join(","),
      MEDMATE_SELECT: "1",
      MEDMATE_ROLLBACK: rollback ? "1" : "",
      MEDMATE_STATE_DIR: stateDir,
    },
  });
  await copyFile(path.join(repoRoot, "tools/medmate/dispatch.mjs"), path.join(stateDir, "dispatch.mjs")).catch(
    () => {},
  );
} finally {
  if (loggedIn) {
    await run("docker", ["logout", "ghcr.io"]).catch(() => {});
  }
}

async function readStdin() {
  const chunks = [];
  for await (const chunk of process.stdin) chunks.push(chunk);
  return Buffer.concat(chunks).toString("utf8");
}

function run(command, args, input = "", options = {}) {
  return new Promise((resolve, reject) => {
    const child = spawn(command, args, {
      cwd: options.cwd,
      env: options.env ?? process.env,
      stdio: ["pipe", "inherit", "inherit"],
    });
    child.on("error", reject);
    child.on("exit", (code) => {
      if (code === 0) resolve();
      else reject(new Error(`${command} exited ${code}`));
    });
    child.stdin.end(input);
  });
}
