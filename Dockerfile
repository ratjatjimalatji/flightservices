# Two stages: Maven builds the jar, then only the jar goes into a small Java 17 runtime image.
#   docker build -t flightservices .
#   docker run --network host -v ~/application-local.properties:/app/application-local.properties:ro flightservices
# Secrets (DB password, JWT_SECRET) are never baked in: mount application-local.properties
# or pass environment variables (DB_PASSWORD, JWT_SECRET, ...) at run time.

# ---- build ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
# Dependencies first, so they stay cached until pom.xml changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# Tests already ran in CI (mvn verify) before the image is built.
RUN mvn -B -q package -DskipTests

# ---- run ----
FROM eclipse-temurin:17-jre
WORKDIR /app
# Run as a normal user, not root.
RUN useradd --system --uid 10001 spring
COPY --from=build /src/target/flightservices.jar app.jar
USER spring
# A free-tier instance has ~1 GB RAM shared with MariaDB: cap the heap.
ENV JAVA_TOOL_OPTIONS="-Xms128m -Xmx384m"
EXPOSE 8080
# Spring reads ./application-local.properties (spring.config.import), i.e. /app/application-local.properties.
ENTRYPOINT ["java", "-jar", "app.jar"]
