FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN groupadd --system planner && useradd --system --gid planner planner
COPY --from=build /app/target/student-planner-0.0.1-SNAPSHOT.jar app.jar
USER planner
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
