# Build from this folder:  docker build -t minibank/notification-service .
# Stage 1: build the jar with Maven on JDK 21
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
# Download dependencies first: this layer is cached until pom.xml changes
RUN mvn -q -B dependency:go-offline
COPY src ./src
# Tests run in CI and locally with Testcontainers; the image build only packages
RUN mvn -q -B package -DskipTests

# Stage 2: small runtime image, non-root user
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --create-home app
USER 10001                      # numeric: lets Kubernetes verify runAsNonRoot
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8083
# Respect the container's memory limit instead of the host's
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
