# ---------- 1) build the jar ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

# copy the Maven wrapper and pom first (faster rebuilds)
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# the wrapper must use Linux line endings and be executable
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

COPY src ./src
RUN ./mvnw -B -DskipTests package

# ---------- 2) run it ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

# Render sets the PORT variable, application.properties reads it (server.port=${PORT:8080})
EXPOSE 8080

# small memory settings so the app fits on a 512 MB free instance
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+UseSerialGC", "-Xss512k", "-jar", "app.jar"]