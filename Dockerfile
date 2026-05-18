FROM eclipse-temurin:21-jre-jammy

WORKDIR /app
COPY build/libs/catalog-ingestion-service-*.jar /app/app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
