FROM node:22-bookworm-slim AS deps
WORKDIR /app
COPY packages/ui/package.json packages/ui/package-lock.json packages/ui/.npmrc /packages/ui/
RUN --mount=type=cache,target=/root/.npm,sharing=locked \
    npm ci --prefix /packages/ui --cache /root/.npm --prefer-offline
COPY packages/ui /packages/ui
COPY apps/doctorconsole/package.json ./
RUN --mount=type=cache,target=/pnpm/store,sharing=locked \
    corepack enable && corepack prepare pnpm@10.23.0 --activate \
    && pnpm install --store-dir /pnpm/store

FROM deps AS source
COPY apps/doctorconsole/ ./

FROM source AS format
RUN pnpm format

FROM source AS lint
RUN pnpm lint

FROM source AS typecheck
RUN pnpm typecheck

FROM source AS unit
RUN pnpm unit

FROM source AS integration
RUN pnpm integration

FROM source AS build
ENV VITE_API_BASE_URL=https://clinic-server.medmate.in
RUN pnpm build

FROM nginx:1.27-alpine AS runtime
COPY apps/doctorconsole/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 3206
