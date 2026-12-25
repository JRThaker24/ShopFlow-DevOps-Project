# syntax=docker/dockerfile:1

# ---- Stage 1: compile and test with Maven ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Dependencies are a layer of their own: Docker reuses it until pom.xml changes.
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline

# Tests run here; a failing test stops the image build.
COPY src ./src
RUN mvn -B -ntp package

# ---- Stage 2: small runtime image with only the JAR ----
FROM eclipse-temurin:21-jre-alpine-3.24

ARG APP_VERSION=1.0.0
ARG GIT_SHA=unknown
LABEL org.opencontainers.image.title="shopflow" \
      org.opencontainers.image.version="${APP_VERSION}" \
      org.opencontainers.image.revision="${GIT_SHA}"

# A numeric user lets Kubernetes verify runAsNonRoot. The audit folder must belong to it.
RUN addgroup -S -g 10001 shopflow \
    && adduser -S -u 10001 -G shopflow shopflow \
    && mkdir -p /var/log/shopflow \
    && chown 10001:10001 /var/log/shopflow

WORKDIR /app
COPY --from=build /workspace/target/shopflow.jar app.jar

ENV APP_VERSION=${APP_VERSION}
USER 10001:10001
EXPOSE 8080

# Exec form, so Java is process 1 and receives SIGTERM for a graceful shutdown.
# The heap follows the container memory limit; an out-of-memory error restarts the container.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
