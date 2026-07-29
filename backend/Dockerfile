FROM eclipse-temurin:17-jdk-jammy AS builder
WORKDIR /workspace

RUN apt-get update \
    && apt-get install --no-install-recommends -y ca-certificates curl \
    && rm -rf /var/lib/apt/lists/*

COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw \
    && chmod +x mvnw \
    && ./mvnw -B -ntp dependency:go-offline

COPY src src
RUN set -eux; \
    ./mvnw -B -ntp -DskipTests package; \
    jar_file="$(find target -maxdepth 1 -type f -name '*.jar' ! -name '*.original' | head -n 1)"; \
    test -n "$jar_file"; \
    cp "$jar_file" /workspace/app.jar

FROM eclipse-temurin:17-jre-jammy AS runtime
RUN apt-get update \
    && apt-get install --no-install-recommends -y ca-certificates curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 spring \
    && useradd --uid 10001 --gid spring --create-home --home-dir /home/spring spring \
    && mkdir -p /data/avatars \
    && chown -R spring:spring /data/avatars

WORKDIR /app
COPY --from=builder --chown=spring:spring /workspace/app.jar /app/app.jar

USER spring
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=45s --retries=12 \
  CMD curl -fsS http://127.0.0.1:8080/actuator/health/readiness || curl -fsS http://127.0.0.1:8080/actuator/health
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
