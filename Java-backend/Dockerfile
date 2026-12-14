# Multi-stage build shared across all 7 Spring Boot microservices
FROM eclipse-temurin:21-jdk-alpine AS build
ARG SERVICE_DIR=trip-service
WORKDIR /workspace

COPY ${SERVICE_DIR}/mvnw ${SERVICE_DIR}/mvnw
COPY ${SERVICE_DIR}/.mvn ${SERVICE_DIR}/.mvn
COPY ${SERVICE_DIR}/pom.xml ${SERVICE_DIR}/pom.xml
RUN chmod +x ${SERVICE_DIR}/mvnw

WORKDIR /workspace/${SERVICE_DIR}
RUN ./mvnw -B dependency:go-offline

COPY ${SERVICE_DIR}/src src
RUN ./mvnw -B clean package -DskipTests && cp target/*-0.0.1-SNAPSHOT.jar /workspace/app.jar

FROM eclipse-temurin:21-jre-alpine AS runtime
ARG HEALTH_URL=http://localhost:8080/actuator/health
ENV HEALTH_URL=${HEALTH_URL}

RUN apk add --no-cache curl \
    && addgroup -S etms && adduser -S etms -G etms \
    && mkdir -p /app/logs && chown -R etms:etms /app

WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER etms:etms

HEALTHCHECK --interval=15s --timeout=10s --retries=12 --start-period=60s \
  CMD sh -c "curl -fsS ${HEALTH_URL} >/dev/null || exit 1"

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
