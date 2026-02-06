# ─────────────────────────────────────────────────────────────────────────────
# WCAG Standalone Service — Multi-stage Docker build
#
# Bouw:  docker build -t wcag-checker:4.0 .
# Start: docker run -p 8080:8080 wcag-checker:4.0
#
# De service draait op port 8080 en biedt:
#   GET  /              — Web dashboard
#   POST /api/check     — JSON-rapport API
#   POST /api/check/annotate — Geannoteerd document API
#   GET  /api/docs      — OpenAPI (Swagger) documentatie
# ─────────────────────────────────────────────────────────────────────────────

# ─── Stage 1: Build ──────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-17-alpine AS build

WORKDIR /app

# Kopieer alleen POM's eerst (betere Docker layer caching)
COPY wcag-standalone-service/pom.xml ./wcag-standalone-service/
COPY nifi-wcag-checker-processors/pom.xml ./nifi-wcag-checker-processors/
COPY pom.xml .

# Download dependencies
RUN cd wcag-standalone-service && mvn dependency:go-offline -B 2>/dev/null || true

# Kopieer broncode
COPY nifi-wcag-checker-processors/src ./nifi-wcag-checker-processors/src
COPY wcag-standalone-service/src ./wcag-standalone-service/src

# Bouw de processors eerst (gedeelde checks), dan de standalone service
RUN cd nifi-wcag-checker-processors && mvn install -DskipTests -B -q
RUN cd wcag-standalone-service && mvn package -DskipTests -B -q

# ─── Stage 2: Runtime ────────────────────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine

LABEL maintainer="WCAG Toegankelijkheidsproject"
LABEL description="WCAG 2.1 AA Documentcontrole Service"
LABEL org.opencontainers.image.source="https://github.com/<owner>/wcag-checker"
LABEL org.opencontainers.image.licenses="EUPL-1.2"

# Niet-root gebruiker
RUN addgroup -S wcag && adduser -S wcag -G wcag
USER wcag

WORKDIR /app

COPY --from=build /app/wcag-standalone-service/target/*.jar app.jar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -qO- http://localhost:8080/api/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
