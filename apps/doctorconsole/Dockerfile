FROM node:22-bookworm-slim AS deps
WORKDIR /app
COPY package.json ./
RUN --mount=type=cache,target=/pnpm/store,sharing=locked \
    corepack enable && corepack prepare pnpm@10.23.0 --activate \
    && pnpm install --store-dir /pnpm/store

FROM deps AS source
COPY . .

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
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 3206
