# ============================================================
# 黔能碳溯 · 后端镜像（多阶段：Maven 构建 → Temurin 17 JRE 运行）
# ============================================================
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
# 容器内默认走阿里云 Maven 镜像；海外构建可替换该文件中的 url
RUN mkdir -p /root/.m2
COPY backend/docker-maven-settings.xml /root/.m2/settings.xml
COPY backend/pom.xml ./backend/pom.xml
RUN mvn -q -B -f backend/pom.xml dependency:go-offline || true
RUN printf '<toolchains><toolchain><type>jdk</type><provides><version>17</version><vendor>eclipse-temurin</vendor></provides><configuration><jdkHome>%s</jdkHome></configuration></toolchain></toolchains>\n' "$JAVA_HOME" > /root/.m2/toolchains.xml
COPY backend/src ./backend/src
COPY sql ./sql
RUN mvn -q -B -f backend/pom.xml -DskipTests package

FROM eclipse-temurin:17-jre
LABEL maintainer="qh-energy-carbon-trace platform"
WORKDIR /app
COPY --from=build /workspace/backend/target/qnct-backend.jar /app/qnct-backend.jar
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms512m -Xmx1024m"
EXPOSE 8082
# 本地文件存储目录（STORAGE_TYPE=local 时使用）
VOLUME /app/data
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/qnct-backend.jar \"$@\"", "--"]
