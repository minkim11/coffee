FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /workspace
COPY MockPlatformApplication.java .
RUN javac --add-modules jdk.httpserver -d /out MockPlatformApplication.java

FROM eclipse-temurin:17-jre-alpine

RUN addgroup -S mock \
    && adduser -S mock -G mock

WORKDIR /app
COPY --from=builder --chown=mock:mock /out /app

USER mock
EXPOSE 8080

ENTRYPOINT ["java", "--add-modules", "jdk.httpserver", "-cp", "/app", "MockPlatformApplication"]
