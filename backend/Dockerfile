# syntax=docker/dockerfile:1

# Both base images are pinned by digest as well as tag, so a build uses exactly the image it was
# tested with. Dependabot opens a pull request when the tag points to a newer image (a JDK patch
# or an operating system security fix).

# ---------- Build stage: compile and package the Spring Boot jar ----------
FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS build
WORKDIR /workspace

# Copy only the build definition first. Docker caches each step as a layer, so the
# slow dependency download below is reused until pom.xml changes.
COPY .mvn/ .mvn/
COPY --chmod=755 mvnw ./
COPY pom.xml ./
RUN ./mvnw --batch-mode --no-transfer-progress dependency:go-offline

COPY src/ src/
# Tests already run in CI (mvnw verify), so the image build only packages.
RUN ./mvnw --batch-mode --no-transfer-progress package -DskipTests \
    && cp target/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ---------- Runtime stage: JRE only, running as a non-root user ----------
FROM eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app --no-create-home app

# The jar is split into layers from least to most often changed. A code-only change
# then rebuilds and pushes just the small "application" layer, not every dependency.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER app
EXPOSE 8080

# MaxRAMPercentage sizes the Java heap from the container's memory limit (for example
# on ECS Fargate) instead of the JVM's conservative default of 25%.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "application.jar"]
