# syntax=docker/dockerfile:1.7

# ---- Build ----
# Os testes (unitários e de integração com Testcontainers) executam no pipeline de CI antes da
# geração da imagem; aqui apenas empacotamos o artefato já validado.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests -Djacoco.skip=true \
    && cp target/sl-smart-api-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# ---- Runtime ----
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S slsmart && adduser -S slsmart -G slsmart
WORKDIR /app
COPY --from=build --chown=slsmart:slsmart /workspace/extracted/dependencies/ ./
COPY --from=build --chown=slsmart:slsmart /workspace/extracted/spring-boot-loader/ ./
COPY --from=build --chown=slsmart:slsmart /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=slsmart:slsmart /workspace/extracted/application/ ./
USER slsmart

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD wget -qO- http://127.0.0.1:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
