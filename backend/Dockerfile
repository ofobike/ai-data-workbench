# 阶段 1：在容器内使用 Maven + JDK 21 构建可执行 jar
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN mvn -B -ntp -DskipTests package

# 阶段 2：仅保留 JRE 与 jar，减小运行镜像体积
FROM eclipse-temurin:21-jre AS runtime

ENV TZ=Asia/Shanghai \
    SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8080 \
    LOG_DIR=/app/logs

WORKDIR /app

COPY --from=build /workspace/target/workbench-backend-0.1.0-SNAPSHOT.jar /app/app.jar
# 使用固定 UID/GID 的非 root 运行，日志目录 /app/logs 可由挂载卷覆盖
RUN mkdir -p /app/logs && chown -R 1000:1000 /app

USER 1000:1000

EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
