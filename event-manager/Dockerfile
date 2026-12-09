FROM eclipse-temurin:21-jre-alpine
LABEL authors="slevinkelevra"
WORKDIR /app
COPY event-manager/target/event-manager-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]