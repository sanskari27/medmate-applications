FROM node:22-bookworm-slim AS deps
WORKDIR /src/packages/ui
COPY packages/ui/package.json packages/ui/package-lock.json packages/ui/.npmrc ./
RUN --mount=type=cache,target=/root/.npm,sharing=locked \
    npm ci --cache /root/.npm --prefer-offline
COPY packages/ui/ ./
WORKDIR /src/apps/partnerconsole
COPY apps/partnerconsole/package.json apps/partnerconsole/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm,sharing=locked \
    npm ci --cache /root/.npm --prefer-offline

FROM deps AS source
COPY apps/partnerconsole/ ./

FROM source AS format
RUN npm run format

FROM source AS lint
RUN npm run lint

FROM source AS typecheck
RUN npm run typecheck

FROM source AS unit
RUN npm run unit

FROM source AS build
ARG VITE_GOOGLE_MAPS_API_KEY=
ARG VITE_API_BASE_URL=https://pharmacy-crm.medmate.in
ENV VITE_SITE_URL=https://partnerconsole.medmate.in
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL
ENV VITE_GOOGLE_MAPS_API_KEY=$VITE_GOOGLE_MAPS_API_KEY
RUN npm run build

FROM nginx:1.27-alpine AS runtime
COPY apps/partnerconsole/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/apps/partnerconsole/dist /usr/share/nginx/html
EXPOSE 3204
