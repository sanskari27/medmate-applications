import { execFileSync } from 'node:child_process';
import { access, mkdir, readFile, readdir, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { orderedGates, validateConfig } from './config.mjs';
import { assertDomainPointsHere, publicIpv4 } from './dns.mjs';
import { mergeEnvLines } from './env.mjs';

const RESOLVERS = ['1.1.1.1', '8.8.8.8'];
const CADDY_SITES = '/opt/stack/caddy/sites';
const CREATE_DB = '/opt/stack/postgres/create-app-db.sh';
const DB_ENV_DIR = '/opt/stack/postgres/apps';
const STORAGE_ENV_DIR = '/opt/stack/storage/apps';
// Catalog V10 backfills pictured on the populated medicine_data database.
const HEALTH_ATTEMPTS = 100;

export function shouldTakeDeploy(incoming, desired) {
	if (!/^[0-9]+$/.test(String(incoming ?? ''))) return false;
	if (!desired) return true;
	return BigInt(incoming) >= BigInt(desired);
}

export function healthUrl(name, address, port) {
	const pathName = name === 'pharmacy_crm_server' ? '/actuator/health' : '/';
	return `http://${address}:${port}${pathName}`;
}

export function nextRelease(state, deployed, prior) {
	return {
		previous: prior,
		current: { ...(state.current ?? {}), ...deployed },
	};
}

export function containerName(name) {
	return `${name}-${name}-1`;
}

export async function runtimePlan(repoRoot, name) {
	const directory = path.join(repoRoot, 'apps', name);
	let cwd = `apps/${name}`;
	try {
		const project = JSON.parse(
			await readFile(path.join(directory, 'project.json'), 'utf8'),
		);
		cwd = project.targets?.docker?.options?.cwd ?? cwd;
	} catch (error) {
		if (error.code !== 'ENOENT') throw error;
	}
	if (cwd === '.' || cwd === '') {
		return { context: '.', file: `apps/${name}/Dockerfile` };
	}
	return { context: cwd, file: path.posix.join(cwd, 'Dockerfile') };
}

export function renderCompose(app, build, image) {
	const { name, database } = app.config;
	const networks = database
		? `      web:
        aliases:
          - ${name}
      data: {}`
		: `      web:
        aliases:
          - ${name}`;
	const networkDefs = database
		? `  web:
    external: true
    name: web
  data:
    external: true
    name: data`
		: `  web:
    external: true
    name: web`;
	const source = image
		? `    image: ${image}
    pull_policy: ${image.startsWith('ghcr.io/') ? 'always' : 'never'}`
		: `    build:
      context: ${build.context}
      dockerfile: ${build.dockerfile}
      target: runtime
      args:
        VITE_GOOGLE_MAPS_API_KEY: \${VITE_GOOGLE_MAPS_API_KEY:-}
        VITE_API_BASE_URL: \${VITE_API_BASE_URL:-https://pharmacy-crm.medmate.in}
    image: medmate-${name}`;
	return `name: ${name}
services:
  ${name}:
${source}
    restart: unless-stopped
    env_file:
      - path: ../../../.secrets/${name}.env
        required: false
    networks:
${networks}
networks:
${networkDefs}
`;
}

export async function loadApps(repoRoot) {
	const appsDir = path.join(repoRoot, 'apps');
	let entries = [];
	try {
		entries = await readdir(appsDir, { withFileTypes: true });
	} catch (error) {
		if (error.code === 'ENOENT') return [];
		throw error;
	}
	const apps = [];
	for (const entry of entries) {
		if (!entry.isDirectory()) continue;
		const configPath = path.join(appsDir, entry.name, 'medmate.json');
		try {
			await access(configPath);
		} catch {
			throw new Error(`${entry.name} has no medmate.json`);
		}
		const config = JSON.parse(await readFile(configPath, 'utf8'));
		const errors = validateConfig(config, entry.name);
		if (errors.length > 0) {
			throw new Error(`${configPath}:\n- ${errors.join('\n- ')}`);
		}
		apps.push({ directory: path.join(appsDir, entry.name), config });
	}
	const domains = new Map();
	for (const app of apps) {
		for (const host of appHosts(app.config)) {
			const previous = domains.get(host);
			if (previous) {
				throw new Error(
					`${app.config.name} and ${previous} both use ${host}`,
				);
			}
			domains.set(host, app.config.name);
		}
	}
	return apps;
}

export async function deploy(repoRoot) {
	const release = releaseRequest();
	let apps = await loadApps(repoRoot);
	const state = await readReleaseState(release.stateDir);
	if (release.rollback) {
		apps = apps.filter((app) => state.previous?.[app.config.name]);
	} else if (release.select) {
		const wanted = new Set(release.apps);
		apps = apps.filter((app) => wanted.has(app.config.name));
	}
	if (apps.length === 0) {
		console.log('No apps to deploy.');
		return;
	}
	const address = publicIpv4();
	for (const app of apps) {
		for (const host of appHosts(app.config)) {
			assertDomainPointsHere(host, RESOLVERS, address);
			console.log(`${host} points at ${address}`);
		}
	}
	if (!release.pull) {
		for (const app of apps) {
			for (const gate of orderedGates(app.config.qualityGates)) {
				console.log(`Running ${app.config.name}:${gate}`);
				execFileSync(
					'pnpm',
					['exec', 'nx', 'run', `${app.config.name}:${gate}`],
					{
						cwd: repoRoot,
						stdio: 'inherit',
					},
				);
			}
		}
	}
	const images = new Map();
	if (release.rollback) {
		for (const app of apps) {
			const image = state.previous?.[app.config.name];
			if (!image) {
				throw new Error(`No previous release for ${app.config.name}`);
			}
			images.set(app.config.name, image);
		}
	} else if (release.pull) {
		for (const app of apps) {
			images.set(
				app.config.name,
				`${release.imagePrefix}/${app.config.name}:${release.sha}`,
			);
		}
	}
	const restore = new Map();
	if (release.pull) {
		for (const app of apps) {
			restore.set(app.config.name, captureRunning(app.config.name));
			const image = images.get(app.config.name);
			if (image.startsWith('ghcr.io/')) {
				execFileSync('docker', ['pull', image], { stdio: 'inherit' });
			}
		}
	}
	try {
		for (const app of apps) {
			await startApp(repoRoot, app, images.get(app.config.name));
		}
		if (apps.length > 0) reloadCaddy();
		if (release.pull) {
			for (const app of apps) {
				await assertHealthy(app.config);
			}
		}
	} catch (error) {
		if (release.pull) {
			console.error(error.message);
			console.error('Health check failed. Starting the previous images.');
			for (const app of apps) {
				const previous = restore.get(app.config.name);
				if (!previous) continue;
				await startApp(repoRoot, app, previous);
			}
			reloadCaddy();
		}
		throw error;
	}
	if (release.pull) {
		const deployed = Object.fromEntries(images);
		const prior = Object.fromEntries(
			[...restore.entries()].filter(([, image]) => image),
		);
		await writeReleaseState(
			release.stateDir,
			nextRelease(state, deployed, prior),
		);
	}
	console.log(`Deployed ${apps.map((app) => app.config.name).join(', ')}`);
}

function releaseRequest() {
	const sha = process.env.MEDMATE_SHA ?? '';
	const imagePrefix = process.env.MEDMATE_IMAGE_PREFIX ?? '';
	const pull = sha.length > 0 || process.env.MEDMATE_ROLLBACK === '1';
	return {
		pull,
		rollback: process.env.MEDMATE_ROLLBACK === '1',
		sha,
		imagePrefix,
		select: process.env.MEDMATE_SELECT === '1',
		apps: (process.env.MEDMATE_APPS ?? '')
			.split(',')
			.map((name) => name.trim())
			.filter(Boolean),
		stateDir:
			process.env.MEDMATE_STATE_DIR ??
			path.join(process.env.HOME ?? '/home/medmate', '.medmate-deploy'),
	};
}

async function startApp(repoRoot, app, image) {
	if (app.config.database) await ensureDatabase(repoRoot, app.config.name);
	await ensureStorage(repoRoot, app.config.name);
	await writeCompose(app, image);
	removeLegacyContainer(app.config.name);
	// Every compose file lives in apps/<app>/.medmate. Without -p, Compose
	// names that project "medmate" for every app, and --remove-orphans
	// deletes the other apps.
	const secretFile = path.join(repoRoot, '.secrets', `${app.config.name}.env`);
	const composeArgs = [
		'compose',
		'-p',
		app.config.name,
		'-f',
		composePath(app),
	];
	try {
		await access(secretFile);
		composeArgs.push('--env-file', secretFile);
	} catch {
		// App may have no secrets yet.
	}
	const pull = image?.startsWith('ghcr.io/') ? ['--pull', 'always'] : [];
	composeArgs.push(
		'up',
		'-d',
		...(image ? ['--no-build', ...pull] : ['--build']),
		'--remove-orphans',
	);
	execFileSync('docker', composeArgs, { cwd: repoRoot, stdio: 'inherit' });
	await writeCaddySite(app.config);
}

function captureRunning(name) {
	const container = containerName(name);
	let configured = '';
	try {
		configured = execFileSync(
			'docker',
			['inspect', '-f', '{{.Config.Image}}', container],
			{ encoding: 'utf8' },
		).trim();
	} catch {
		return '';
	}
	if (configured.startsWith('ghcr.io/')) return configured;
	const keep = `medmate-${name}:pre-registry`;
	try {
		execFileSync('docker', ['image', 'inspect', keep], { stdio: 'ignore' });
	} catch {
		execFileSync('docker', ['commit', container, keep], { stdio: 'inherit' });
	}
	return keep;
}

async function assertHealthy(config) {
	const ip = execFileSync(
		'docker',
		[
			'inspect',
			'-f',
			'{{.NetworkSettings.Networks.web.IPAddress}}',
			containerName(config.name),
		],
		{ encoding: 'utf8' },
	).trim();
	if (!ip) throw new Error(`${config.name} has no address on the web network`);
	const url = healthUrl(config.name, ip, config.port);
	let last = new Error(`${url} did not become healthy`);
	for (let attempt = 1; attempt <= HEALTH_ATTEMPTS; attempt += 1) {
		try {
			const response = await fetch(url, { signal: AbortSignal.timeout(5000) });
			if (response.ok) {
				console.log(`${config.name} healthy ${response.status}`);
				return;
			}
			last = new Error(`${url} returned ${response.status}`);
		} catch (error) {
			last = error;
		}
		await new Promise((resolve) => setTimeout(resolve, 3000));
	}
	throw last;
}

function reloadCaddy() {
	execFileSync(
		'docker',
		[
			'exec',
			'caddy-caddy-1',
			'caddy',
			'reload',
			'--config',
			'/etc/caddy/Caddyfile',
		],
		{ stdio: 'inherit' },
	);
}

async function readReleaseState(stateDir) {
	try {
		return JSON.parse(
			await readFile(path.join(stateDir, 'releases.json'), 'utf8'),
		);
	} catch (error) {
		if (error.code === 'ENOENT') return { current: {}, previous: {} };
		throw error;
	}
}

async function writeReleaseState(stateDir, state) {
	await mkdir(stateDir, { recursive: true, mode: 0o700 });
	await writeFile(
		path.join(stateDir, 'releases.json'),
		`${JSON.stringify(state)}\n`,
		{ mode: 0o600 },
	);
}

async function ensureDatabase(repoRoot, name) {
	const dbEnv = path.join(DB_ENV_DIR, `${name}.env`);
	try {
		await access(dbEnv);
	} catch {
		execFileSync(CREATE_DB, [name], { stdio: 'inherit' });
	}
	const created = await readFile(dbEnv, 'utf8');
	const url = created.match(/^DATABASE_URL=(.*)$/m)?.[1];
	if (!url) throw new Error(`${dbEnv} does not contain DATABASE_URL`);
	const secret = path.join(repoRoot, '.secrets', `${name}.env`);
	await mkdir(path.dirname(secret), { recursive: true, mode: 0o700 });
	let current = '';
	try {
		current = await readFile(secret, 'utf8');
	} catch (error) {
		if (error.code !== 'ENOENT') throw error;
	}
	if (!/^DATABASE_URL=/m.test(current)) {
		const next = `${current.trim()}${current.trim() ? '\n' : ''}DATABASE_URL=${url}\n`;
		await writeFile(secret, next, { mode: 0o600 });
	}
}

async function ensureStorage(repoRoot, name) {
	const source = path.join(STORAGE_ENV_DIR, `${name}.env`);
	let incoming = '';
	try {
		incoming = await readFile(source, 'utf8');
	} catch (error) {
		if (error.code === 'ENOENT') return;
		throw error;
	}
	const secret = path.join(repoRoot, '.secrets', `${name}.env`);
	await mkdir(path.dirname(secret), { recursive: true, mode: 0o700 });
	let current = '';
	try {
		current = await readFile(secret, 'utf8');
	} catch (error) {
		if (error.code !== 'ENOENT') throw error;
	}
	const next = mergeEnvLines(current, incoming);
	if (next !== current && next !== `${current.trim()}\n`) {
		await writeFile(secret, next, { mode: 0o600 });
	}
}

function removeLegacyContainer(name) {
	try {
		execFileSync('docker', ['rm', '-f', `medmate-${name}-1`], {
			stdio: 'ignore',
		});
	} catch {
		// The shared Compose project is already gone.
	}
}

function composePath(app) {
	return path.join(app.directory, '.medmate', 'compose.yaml');
}

export function composeBuild(dockerCwd, name) {
	// The compose file lives in apps/<app>/.medmate. A repo-root Docker build is three levels up.
	if (dockerCwd === '.' || dockerCwd === '') {
		return { context: '../../..', dockerfile: `apps/${name}/Dockerfile` };
	}
	return { context: '..', dockerfile: 'Dockerfile' };
}

async function dockerCwd(app) {
	try {
		const project = JSON.parse(
			await readFile(path.join(app.directory, 'project.json'), 'utf8'),
		);
		return project.targets?.docker?.options?.cwd ?? `apps/${app.config.name}`;
	} catch (error) {
		if (error.code === 'ENOENT') return `apps/${app.config.name}`;
		throw error;
	}
}

async function writeCompose(app, image) {
	const build = image
		? null
		: composeBuild(await dockerCwd(app), app.config.name);
	const file = composePath(app);
	await mkdir(path.dirname(file), { recursive: true });
	await writeFile(file, renderCompose(app, build, image));
}

export function appHosts(config) {
	return [config.domain, ...(config.domains ?? [])];
}

export function renderCaddySite(config, host) {
	return `${host} {
	encode zstd gzip
	header {
		X-Content-Type-Options nosniff
		Referrer-Policy strict-origin-when-cross-origin
		Strict-Transport-Security "max-age=15552000"
	}
	# The pharmacy map is a same-origin iframe. Other sites still cannot frame the app.
	@map path /pharmacy-pin/*
	header @map X-Frame-Options SAMEORIGIN
	@app {
		not path /pharmacy-pin/*
	}
	header @app X-Frame-Options DENY
	reverse_proxy ${config.name}:${config.port}
}
`;
}

async function writeCaddySite(config) {
	for (const host of appHosts(config)) {
		const file = path.join(CADDY_SITES, `${host}.caddy`);
		await writeFile(file, renderCaddySite(config, host));
	}
}
