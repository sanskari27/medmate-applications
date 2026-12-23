FROM maven:3.9-eclipse-temurin-21 AS dev
WORKDIR /app
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -DskipTests dependency:go-offline
COPY src ./src

FROM dev AS format
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B spotless:check

FROM dev AS lint
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B spotless:check

FROM dev AS typecheck
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -DskipTests compile

FROM dev AS unit
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B test

FROM dev AS integration
USER root
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends postgresql \
    && rm -rf /var/lib/apt/lists/*
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    set -eu; \
    cluster="$(pg_lsclusters --no-header | awk 'NR==1 {print $1, $2}')"; \
    pg_ctlcluster $cluster start; \
    su postgres -c "psql -v ON_ERROR_STOP=1 -c \"ALTER USER postgres WITH PASSWORD 'postgres'\""; \
    su postgres -c "psql -tc \"SELECT 1 FROM pg_database WHERE datname = 'pharmacy_crm_server'\"" | grep -q 1 \
      || su postgres -c "createdb pharmacy_crm_server"; \
    su postgres -c "psql -tc \"SELECT 1 FROM pg_database WHERE datname = 'pharmacy_crm_catalog'\"" | grep -q 1 \
      || su postgres -c "createdb pharmacy_crm_catalog"; \
    su postgres -c "psql -d pharmacy_crm_catalog -c \"CREATE EXTENSION IF NOT EXISTS pg_trgm\""; \
    SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:5432/pharmacy_crm_server" \
    SPRING_DATASOURCE_USERNAME=postgres \
    SPRING_DATASOURCE_PASSWORD=postgres \
    SPRING_CATALOG_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:5432/pharmacy_crm_catalog" \
    SPRING_CATALOG_DATASOURCE_USERNAME=postgres \
    SPRING_CATALOG_DATASOURCE_PASSWORD=postgres \
    JWT_SECRET="integration-test-secret-32-characters" \
    mvn -B verify

FROM dev AS build
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -DskipTests package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
RUN useradd --system --no-create-home medmate
COPY --from=build /app/target/pharmacy_crm_server-0.0.1.jar /app/app.jar
ENV PORT=8082
ENV TZ=Asia/Kolkata
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8082
USER medmate
# Set the heap and other JVM options per host with JAVA_TOOL_OPTIONS in the env file.
ENTRYPOINT ["java", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
