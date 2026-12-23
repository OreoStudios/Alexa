FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn --batch-mode --no-transfer-progress verify

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/alexa-0.1.0-SNAPSHOT.jar /app/alexa.jar
# A new volume mounted here takes over this owner, so the unprivileged user can write to it.
RUN mkdir -p /app/data && chown -R 10001:10001 /app/data
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/alexa.jar"]
