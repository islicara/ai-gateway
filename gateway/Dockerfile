FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre
LABEL org.opencontainers.image.licenses="Apache-2.0"
RUN useradd --system --create-home --uid 10001 app
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8090 8091
ENTRYPOINT ["java", "-jar", "app.jar"]
