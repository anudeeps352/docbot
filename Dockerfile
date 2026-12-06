# syntax=docker/dockerfile:1

# ---- build ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- runtime ----
# Multi-arch base image: works on x86_64 and ARM64 (Oracle Ampere A1)
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 docbot \
 && mkdir -p /app/data /app/secrets \
 && chown -R docbot /app
COPY --from=build /src/target/docbot-*.jar /app/docbot.jar
USER docbot
ENV JAVA_OPTS="-XX:MaxRAMPercentage=60"
VOLUME ["/app/data"]
# "$@" passes extra arguments through, e.g. `docker compose run --rm docbot ingest`
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/docbot.jar \"$@\"", "--"]
