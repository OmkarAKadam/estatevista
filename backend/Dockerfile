# EstateVista V2 backend — minimal Java 21 Linux runtime image.
#
# Build context must be the repository root (the frontend sources live in
# <repo>/frontend and are copied into the JAR by the backend Maven build):
#   docker build -f backend/Dockerfile -t estatevista-backend .
#
# Runtime notes (approved Stage 9.3 single-origin topology):
# - Java 21 on Linux.
# - Spring profile `prod` (secure cookie, native forwarded headers, explicit
#   production origins/database).
# - Memory ceiling: 75% of the container memory limit (Render Free = 512 MB).
# - Graceful shutdown: Spring Boot graceful shutdown on SIGTERM (Render sends
#   SIGTERM during zero-downtime deploys and waits maxShutdownDelaySeconds).

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY backend/pom.xml backend/pom.xml
COPY backend/src backend/src
COPY frontend ./frontend
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/backend/target/estatevista-backend-*.jar app.jar

ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Dserver.shutdown=graceful"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar /app/app.jar"]
