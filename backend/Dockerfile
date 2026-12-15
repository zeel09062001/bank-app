FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/app.jar app.jar

RUN addgroup -s -g 1001 app && adduser -S -u 1001 -G app app

USER 1001
EXPOSE 8080
ENTRYPOINT [ "java","-XX:MaxRAMPercentage=75", "-jar", "app.jar" ]