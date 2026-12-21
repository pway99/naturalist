# syntax=docker/dockerfile:1.29.0
# Builds the two images a deployment runs, from source, so anyone can build them from a clone:
#   docker build --target app -t naturalist-app .
#   docker build --target db-init -t naturalist-db-init .

# The naturalist app (ADR-030): static files, built here and copied beside the jar. Node runs only at build time; the
# runtime image stays JRE only. Pinned by full version; keep it equal to apps/naturalist-app/.nvmrc.
FROM node:26.15.1-trixie-slim AS ui-build
WORKDIR /ui
# Manifest and lockfile first, so the install layer is reused while only the client's source changes.
COPY apps/naturalist-app/package.json apps/naturalist-app/package-lock.json apps/naturalist-app/.npmrc ./
RUN --mount=type=cache,target=/root/.npm npm ci --ignore-scripts
COPY apps/naturalist-app/ ./
RUN npm run build

FROM maven:3.9.16-eclipse-temurin-25-noble AS build
WORKDIR /src
# The client is not part of the reactor: leaving it out keeps a client change from rebuilding the jar.
COPY --exclude=apps/naturalist-app . .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B -DskipTests package -pl apps/management-console,apps/test-db-seeder -am \
    && mkdir /out \
    && cp apps/management-console/target/management-console-*.jar /out/app.jar \
    && cp apps/test-db-seeder/target/test-db-seeder-*-jar-with-dependencies.jar /out/db-init.jar

# Runtime JDK is pinned by full Temurin version, so a JDK change arrives as a visible Dependabot PR.
# 25.0.5.1_2 is the build Adoptium names as fixing CVE-2026-114938 (Java4Shell):
# https://adoptium.net/news/2026/11/temurin-november-2026-cspu-java4shell

# Creates the schema and loads the public catalog. See DeploymentDbInitializer.
FROM eclipse-temurin:25.0.5.1_2-jre-noble AS db-init
RUN useradd --system --uid 10001 --create-home naturalist \
    && mkdir -p /data/images && chown -R naturalist /data
COPY --from=build /out/db-init.jar /opt/naturalist/db-init.jar
USER naturalist
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -cp /opt/naturalist/db-init.jar com.naturalist.seeder.DeploymentDbInitializer"]

# The packaged web application. Listed last so a plain `docker build .` produces it.
FROM eclipse-temurin:25.0.5.1_2-jre-noble AS app
RUN useradd --system --uid 10001 --create-home naturalist \
    && mkdir -p /data/images && chown -R naturalist /data
COPY --from=build /out/app.jar /opt/naturalist/app.jar
# Served under /app by ClientConfiguration, from beside the jar rather than inside it (ADR-030 D6).
COPY --from=ui-build /ui/build /opt/naturalist/client
USER naturalist
WORKDIR /home/naturalist
ENV NATURALIST_IMAGES_ROOT=/data/images
ENV NATURALIST_CLIENT_ROOT=/opt/naturalist/client
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75 $JAVA_OPTS -jar /opt/naturalist/app.jar"]
