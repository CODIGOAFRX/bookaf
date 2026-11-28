# syntax=docker/dockerfile:1
# Construcción multi-stage: Maven + Temurin 21 → JRE 21 con usuario no root.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B -DskipTests -pl bookaf-bootstrap -am package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S bookaf && adduser -S bookaf -G bookaf
WORKDIR /app
COPY --from=build /src/bookaf-bootstrap/target/bookaf-bootstrap-*.jar /app/bookaf.jar
USER bookaf
ENV SPRING_PROFILES_ACTIVE=postgres \
    BOOKAF_DB_HOST=postgres \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/bookaf.jar"]
