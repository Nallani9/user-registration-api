FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY dbscripts/schema.sql dbscripts/
COPY src/ src/
RUN mvn -B -ntp clean verify

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/user-registration-api-*.jar app.jar
USER 10001:10001
EXPOSE 8443
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
