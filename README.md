# medmate-applications

Nx workspace for Medmate apps. Merging to `main` publishes images for the changed apps and the VPS starts those exact commits.

## Add an app

Run this on the server, inside the repo:

```bash
pnpm medmate add \
  --name clinic \
  --kind next \
  --domain clinic.medmate.in \
  --port 3000 \
  --database true \
  --gates format,lint,typecheck,unit,integration,build,docker
```

`--gates none` turns every gate off. The fields are all required.

| Field | Meaning |
|---|---|
| `name` | Directory name and container name. Lowercase, starts with a letter, then letters, numbers, or underscores. |
| `kind` | `next`, `react`, `node-express`, `python-fastapi`, or `java-springboot`. |
| `domain` | Exact hostname to serve. A subdomain is just a hostname. |
| `port` | Port the process listens on inside the container. |
| `database` | `true` creates a private Postgres database and grants `medmate_remote` access. |
| `qualityGates` | Any of `format`, `lint`, `typecheck`, `unit`, `integration`, `build`, `docker`, in that order. |

`react` is a Vite single-page app served by its own container. `node-express` is TypeScript. `python-fastapi` is FastAPI. `java-springboot` is Maven and Java 21.

The app config is `apps/<name>/medmate.json`.

## Deploy rules

Open a pull request. CI runs each changed app's quality gates. `main` does not accept a direct push.

Merging publishes `ghcr.io/<repo>/<app>:<commit>` for the apps that changed, then the VPS checks out that commit and pulls those images. It does not build them. A failed health check starts the images that were running before the swap.

DNS for each domain must already be an A record to this server's public IPv4 address. The check uses 1.1.1.1 and 8.8.8.8. If either resolver does not return only that address, deploy stops before it replaces containers.

`database: true` calls `/opt/stack/postgres/create-app-db.sh`. The app container receives `DATABASE_URL` for host `postgres` on the private `data` network. Your laptop still uses `medmate_remote` and chooses the database name.

Caddy on this server receives a site file for the domain and proxies to the container.

Flyway runs when the new process starts. Rollback starts the previous image and does not undo a migration.

To deploy a commit that already has images, or to start the previous release, run the Deploy workflow manually. Use the `sha` input or the `rollback` input. A later merge to `main` deploys that merge.

`pnpm medmate deploy` on the server still builds from the checkout. The GitHub path does not use it that way.

## GitHub

These Actions secrets are required:

| Secret | Value |
|---|---|
| `MEDMATE_SSH_PRIVATE_KEY` | Private key that can SSH to the server as `medmate` |
| `MEDMATE_HOST` | Server address |
| `MEDMATE_USER` | `medmate` |
| `MEDMATE_APP_ENVS` | Env bundle written to `.secrets/` on each deploy |

`MEDMATE_APP_ENVS` format:

```text
--- clinic_server
API_TOKEN=replace-me
--- admin
VITE_API_BASE_URL=https://pharmacy-crm.medmate.in
```

`VITE_*` values are passed when the image is built. The other values are written on the server and are not committed.

The server pulls the deploy commit with its own read-only GitHub deploy key. The Actions key can only run the deploy wrapper.
