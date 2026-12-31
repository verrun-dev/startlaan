# syntax=docker/dockerfile:1
FROM node:22-bookworm-slim AS node
FROM maven:3.9-eclipse-temurin-21 AS build
COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules/npm /usr/local/lib/node_modules/npm
RUN ln -s ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm
WORKDIR /src
COPY . .
ENV MAVEN_OPTS="-XX:ActiveProcessorCount=2 -Xmx768m" \
    JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2"
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    --mount=type=cache,target=/root/.npm,sharing=locked \
    mvn -B -ntp -DskipTests -Dkotlin.compiler.daemon=false package

FROM nginx:alpine AS web
COPY --from=build /src/frontend/target/ui/dist/ /usr/share/nginx/html/
COPY frontend/openapi/ /usr/share/nginx/html/openapi/
COPY docker/default.conf.template /etc/nginx/templates/default.conf.template

FROM eclipse-temurin:21-jre-jammy AS backend
WORKDIR /app
COPY --from=build /src/app/target/startlaan.jar /src/kontaktregister/target/kontaktregister.jar ./
USER 10001
ENTRYPOINT ["java", "-XX:ActiveProcessorCount=2", "-XX:MaxRAMPercentage=55", "-jar"]
CMD ["startlaan.jar"]
