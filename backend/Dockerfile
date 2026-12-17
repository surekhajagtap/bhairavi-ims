# Bhairavi API image (TRD section 8): build with Maven, run on a small Java 21 runtime as a non-root user.
# Built from the repo root:  docker build -f backend/Dockerfile -t bhairavi-api backend
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -ntp -q dependency:go-offline
COPY src src
RUN ./mvnw -B -ntp -q -DskipTests package && cp target/bhairavi-api-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
 && useradd --system --uid 10001 --home /app bhairavi
WORKDIR /app
COPY --from=build /app.jar /app/app.jar
USER bhairavi
ENV TZ=UTC \
    JAVA_TOOL_OPTIONS="-Xmx1g -XX:+ExitOnOutOfMemoryError -Duser.timezone=UTC"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD curl -fsS http://localhost:8080/api/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
