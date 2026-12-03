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
    mvn -B -Dtest=MessageTest test

FROM dev AS integration
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -Dtest=MessageIT test

FROM dev AS build
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -DskipTests package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
COPY --from=build /app/target/__NAME__-0.0.1.jar /app/app.jar
ENV PORT=__PORT__
EXPOSE __PORT__
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
