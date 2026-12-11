FROM eclipse-temurin:21-jre-alpine
LABEL authors="slevinkelevra"
WORKDIR /app
COPY event-notificator/target/event-notificator-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
