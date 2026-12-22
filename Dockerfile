FROM maven:3.10.2-eclipse-temurin-27 AS build

WORKDIR /workspace
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre

RUN apt-get update \
    && apt-get install -y --no-install-recommends tesseract-ocr tesseract-ocr-eng \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
RUN useradd --system --create-home appuser \
    && mkdir -p /app/.rag-cache \
    && chown -R appuser:appuser /app

USER appuser

EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
