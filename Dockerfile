# Stage 1: Build the React + Vite frontend
FROM node:22-alpine AS frontend-build
WORKDIR /app/frontend

COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci

COPY frontend/ ./
# vite.config.ts outputs to ../src/main/resources/static -> /app/src/main/resources/static
RUN npm run build

# Stage 2: Resolve Maven dependencies and package the Spring Boot jar
FROM eclipse-temurin:17-jdk AS backend-build
WORKDIR /app

COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src src
COPY --from=frontend-build /app/src/main/resources/static src/main/resources/static
RUN ./mvnw -B package -DskipTests

# Stage 3: Minimal non-root JRE runtime with extracted layers + AppCDS
FROM eclipse-temurin:17-jre AS runtime
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app

COPY --from=backend-build /app/target/*.jar /tmp/app.jar
RUN java -Djarmode=tools -jar /tmp/app.jar extract --destination /app/application \
    && rm /tmp/app.jar \
    && cd /app/application \
    && SPRING_PROFILES_ACTIVE=prod \
       JWT_SECRET=cds-build-training-key-at-least-32-chars \
       DB_HOST=localhost DB_PORT=5432 DB_NAME=school DB_USERNAME=cds DB_PASSWORD=cds \
       java -XX:MaxRAMPercentage=75.0 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 \
            -XX:ArchiveClassesAtExit=/app/application/application.jsa \
            -Dspring.context.exit=onRefresh \
            -Dspring.flyway.enabled=false \
            -Dspring.jpa.hibernate.ddl-auto=none \
            -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
            -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
            -Dspring.datasource.hikari.initialization-fail-timeout=0 \
            -jar /app/application/app.jar \
    && test -s /app/application/application.jsa \
    && chown -R app:app /app/application

WORKDIR /app/application
USER app

ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-XX:SharedArchiveFile=/app/application/application.jsa", "-jar", "/app/application/app.jar"]
