FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /workspace

COPY gradlew gradlew.bat settings.gradle build.gradle ./
COPY gradle ./gradle
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon

COPY src ./src
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:17-jre-alpine

RUN apk add --no-cache curl \
    && addgroup -S coffee \
    && adduser -S coffee -G coffee

WORKDIR /app
COPY --from=builder --chown=coffee:coffee /workspace/build/libs/coffee-0.0.1-SNAPSHOT.jar app.jar

USER coffee
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
