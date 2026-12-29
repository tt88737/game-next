# syntax=docker/dockerfile:1
FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /build

COPY pom.xml ./
COPY platform-common/pom.xml platform-common/
COPY module-system/pom.xml module-system/
COPY module-member/pom.xml module-member/
COPY module-finance/pom.xml module-finance/
COPY module-game/pom.xml module-game/
COPY module-activity/pom.xml module-activity/
COPY module-report/pom.xml module-report/
COPY app-bootstrap/pom.xml app-bootstrap/

RUN mvn -B -q dependency:go-offline

COPY platform-common platform-common
COPY module-system module-system
COPY module-member module-member
COPY module-finance module-finance
COPY module-game module-game
COPY module-activity module-activity
COPY module-report module-report
COPY app-bootstrap app-bootstrap

RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S gamenext && adduser -S gamenext -G gamenext
COPY --from=builder /build/app-bootstrap/target/app-bootstrap-*.jar app.jar
RUN mkdir -p /app/uploads && chown -R gamenext:gamenext app.jar /app/uploads

USER gamenext
EXPOSE 8810

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8810/api/v1/health >/dev/null 2>&1 || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
