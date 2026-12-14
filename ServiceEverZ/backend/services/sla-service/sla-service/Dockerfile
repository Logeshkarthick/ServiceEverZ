# Build stage
FROM maven:3.9-eclipse-temurin-21 AS builder
 
WORKDIR /build
 
COPY pom.xml .
COPY settings.xml /root/settings.xml
COPY src ./src
 
RUN --mount=type=cache,target=/root/.m2 mvn clean package -DskipTests -s /root/settings.xml
 
# Runtime stage
FROM eclipse-temurin:21-jre-jammy
 
WORKDIR /app
 
COPY --from=builder /build/target/*.jar app.jar
 
EXPOSE 8081
 
ENTRYPOINT ["java", "-jar", "app.jar"]
 