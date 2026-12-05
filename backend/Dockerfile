# syntax=docker/dockerfile:1

FROM eclipse-temurin:25-jdk AS builder
WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src/ src/
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:25-jre AS runtime
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system procureflow \
    && useradd --system --gid procureflow --create-home --home-dir /home/procureflow procureflow \
    && mkdir -p /var/lib/procureflow/uploads \
    && chown -R procureflow:procureflow /app /var/lib/procureflow

COPY --from=builder --chown=procureflow:procureflow /app/target/*.jar /app/app.jar

USER procureflow

ENV SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8080 \
    INVOICE_STORAGE_DIR=/var/lib/procureflow/uploads

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl --fail --silent "http://127.0.0.1:${PORT:-${SERVER_PORT:-8080}}/actuator/health" || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
