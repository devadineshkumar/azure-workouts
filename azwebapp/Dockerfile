# Multi-stage build: compile the app, then run it on a lightweight Alpine JRE image.
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy pom first to improve layer cache reuse for dependencies.
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Copy source and package the Spring Boot jar.
COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Spring Boot default port (also configured in application.properties).
EXPOSE 8080

# Copy fat jar built by spring-boot-maven-plugin.
COPY --from=build /app/target/azwebapp-1.0-SNAPSHOT.jar app.jar

ENTRYPOINT ["java", "-jar", "/app/app.jar"]

