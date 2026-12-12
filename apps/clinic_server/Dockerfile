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
    mvn -B -DskipTests compile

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
    su postgres -c "psql -tc \"SELECT 1 FROM pg_database WHERE datname = 'clinic_server'\"" | grep -q 1 \
      || su postgres -c "createdb clinic_server"; \
    DATABASE_URL="jdbc:postgresql://127.0.0.1:5432/clinic_server" \
    SPRING_DATASOURCE_USERNAME=postgres \
    SPRING_DATASOURCE_PASSWORD=postgres \
    mvn -B verify

FROM dev AS build
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -DskipTests package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
COPY --from=build /app/target/clinic_server-0.0.1.jar /app/app.jar
ENV PORT=8081
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
