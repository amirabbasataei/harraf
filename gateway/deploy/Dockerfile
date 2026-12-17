# Packages the output of "./gradlew installDist". Nothing is compiled here.
# Build from the gateway folder: docker build -f deploy/Dockerfile -t harraf-gateway:current .
FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -u 10001 harraf && mkdir /data && chown harraf /data
COPY build/install/harraf-gateway/lib /app/lib
USER harraf
WORKDIR /data
ENV HOST=0.0.0.0 PORT=8080 USAGE_FILE=/data/usage.csv
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s CMD wget -q -O /dev/null http://127.0.0.1:8080/health
ENTRYPOINT ["java", "-Xmx160m", "-XX:+UseSerialGC", "-XX:+ExitOnOutOfMemoryError", "-cp", "/app/lib/*", "ir.harraf.gateway.MainKt"]
