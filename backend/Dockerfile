# Build the Spring Boot application with the same Java major version as the project.
FROM maven:3.9.16-eclipse-temurin-25 AS build

WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

# Use a JRE-only runtime image and a non-root application account.
FROM eclipse-temurin:25-jre

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app app

COPY --from=build --chown=app:app /workspace/target/expense-tracker-0.0.1-SNAPSHOT.jar ./app.jar

USER app

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=10 \
    CMD curl --fail --silent http://127.0.0.1:8080/api/expenses || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
