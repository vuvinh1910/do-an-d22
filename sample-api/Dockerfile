# Stage 1: Build Sample Target API JAR using Maven + Java 21
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

COPY pom.xml .
COPY backend/pom.xml backend/pom.xml
COPY worker/pom.xml worker/pom.xml
COPY sample-api/pom.xml sample-api/pom.xml

RUN --mount=type=cache,target=/root/.m2 mvn -pl sample-api -am dependency:go-offline -B

COPY sample-api/src sample-api/src
RUN --mount=type=cache,target=/root/.m2 mvn -pl sample-api -am package -DskipTests -B

# Stage 2: Minimal JRE runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache wget
COPY --from=builder /workspace/sample-api/target/sample-api-*.jar app.jar

EXPOSE 8088
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
