FROM node:24-bookworm-slim AS web
WORKDIR /web
COPY apps/management-web/package.json apps/management-web/package-lock.json ./
RUN npm ci
COPY apps/management-web/index.html apps/management-web/tsconfig.json apps/management-web/vite.config.ts ./
COPY apps/management-web/src ./src
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /api
COPY apps/management-api/pom.xml ./
COPY apps/management-api/src ./src
COPY --from=web /web/dist/ ./src/main/resources/static/
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy
RUN groupadd --system academy && useradd --system --gid academy --home-dir /app academy
WORKDIR /app
COPY --from=api --chown=academy:academy /api/target/management-0.0.1-SNAPSHOT.jar ./management.jar
USER academy
ENV SPRING_PROFILES_ACTIVE=deploy
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=32m -XX:MaxDirectMemorySize=32m -Xss512k -XX:+ExitOnOutOfMemoryError"
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/management.jar"]
