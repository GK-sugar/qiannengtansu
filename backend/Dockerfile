# syntax=docker/dockerfile:1.7
# ============================================================
# 黔能碳溯 · 后端镜像（多阶段：Maven 构建 → Temurin 17 JRE 运行）
# ============================================================
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
# 容器内默认走阿里云 Maven 镜像；海外构建可替换该文件中的 url
COPY backend/docker-maven-settings.xml /workspace/maven-settings.xml
COPY backend/pom.xml ./backend/pom.xml
COPY backend/src ./backend/src
# 依赖仓库使用 BuildKit cache mount，重复构建命中本地缓存；不再执行易挂起的 go-offline
RUN --mount=type=cache,target=/root/.m2/repository,sharing=locked \
    mvn -q -B -s /workspace/maven-settings.xml -f backend/pom.xml -DskipTests package

FROM eclipse-temurin:17-jre
LABEL maintainer="qh-energy-carbon-trace platform"
WORKDIR /app
COPY --from=build /workspace/backend/target/qnct-backend.jar /app/qnct-backend.jar
RUN groupadd --system --gid 10001 qnct \
    && useradd --system --uid 10001 --gid qnct --home-dir /app --shell /usr/sbin/nologin qnct \
    && mkdir -p /app/data && chown -R 10001:10001 /app
USER 10001:10001
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms512m -Xmx1024m"
EXPOSE 8082
# 本地文件存储目录（STORAGE_TYPE=local 时使用）
VOLUME /app/data
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/qnct-backend.jar \"$@\"", "--"]
