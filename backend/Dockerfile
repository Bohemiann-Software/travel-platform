# ==============================================================================
# Multi-Stage Dockerfile for Spring Boot Backend
# Produces an optimized, secure, and minimal runtime image (<200MB)
# ==============================================================================

# Stage 1: Build the application artifact
FROM maven:3.9.8-eclipse-temurin-17-alpine AS builder
WORKDIR /workspace

# Pre-cache Maven dependencies
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source tree and compile executable JAR
COPY src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Minimal Distroless/Alpine JRE Runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Run as non-privileged user for container security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
USER appuser

# Copy built JAR from builder stage
COPY --from=builder /workspace/target/*.jar app.jar

EXPOSE 8080

# Configure JVM flags for 512 MB containerized environment (Render Free tier)
ENV JAVA_OPTS="-XX:MaxRAMPercentage=65.0 -XX:MaxMetaspaceSize=128m -Xss256k -XX:+UseSerialGC -Djava.security.egd=file:/dev/./urandom"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
