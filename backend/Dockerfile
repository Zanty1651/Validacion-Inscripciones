# Dockerfile multi-etapa para backend Spring Boot
# Etapa 1: Build con Maven
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /app

# Copiar pom.xml y descargar dependencias (cache layer)
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copiar código fuente y compilar
COPY src ./src
RUN mvn clean package -DskipTests -B

# Etapa 2: Runtime con JRE 17 slim
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Usuario no-root para seguridad
RUN addgroup -g 1000 -S appgroup && \
    adduser -u 1000 -S appuser -G appgroup

# Copiar JAR compilado
COPY --from=build /app/target/*.jar app.jar

# Cambiar ownership
RUN chown -R appuser:appgroup /app

USER appuser

# Puerto (Render usa PORT env var)
EXPOSE 8080

# Health check
HEALTHCHECK --interval=30s --timeout=10s --start-period=40s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/actuator/health || exit 1

# Entry point
ENTRYPOINT ["java", "-jar", "app.jar"]