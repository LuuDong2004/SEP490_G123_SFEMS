# Ảnh máy chủ ứng dụng: build sfems.jar bằng Gradle wrapper (JDK 25), chạy trên JRE 25.
# Có pg_dump 18 để job sao lưu chạy được trong container (APP_BACKUP_PG_DUMP).
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon --version
COPY src src
RUN ./gradlew --no-daemon bootJar \
    && find build/libs -name '*.jar' ! -name '*-plain.jar' -exec cp {} /sfems.jar \;

FROM eclipse-temurin:25-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl gnupg \
    && install -d /usr/share/postgresql-common/pgdg \
    && curl -fsSL -o /usr/share/postgresql-common/pgdg/apt.postgresql.org.asc https://www.postgresql.org/media/keys/ACCC4CF8.asc \
    && . /etc/os-release \
    && echo "deb [signed-by=/usr/share/postgresql-common/pgdg/apt.postgresql.org.asc] https://apt.postgresql.org/pub/repos/apt ${VERSION_CODENAME}-pgdg main" \
        > /etc/apt/sources.list.d/pgdg.list \
    && apt-get update \
    && apt-get install -y --no-install-recommends postgresql-client-18 \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 --home-dir /app sfems \
    && mkdir -p /app /backups && chown sfems /app /backups
WORKDIR /app
COPY --from=build /sfems.jar /app/sfems.jar
ENV APP_BACKUP_DIR=/backups \
    APP_BACKUP_PG_DUMP=/usr/lib/postgresql/18/bin/pg_dump \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
USER sfems
EXPOSE 8888
HEALTHCHECK --interval=30s --timeout=5s --start-period=180s --retries=3 \
    CMD curl -fsS http://localhost:8888/actuator/health || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/sfems.jar"]
