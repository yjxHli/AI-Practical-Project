# syntax=docker/dockerfile:1.7

# 生产镜像：人才智库系统后端（Maven 多模块 / Spring Boot 3.2.5 / Java 17）
# 构建上下文：backend/
# 用法（默认构建网关 8080）：
#   docker build -t talent/gateway-service:1.0.0 ^
#     --build-arg SERVICE_MODULE=gateway-service --build-arg SERVICE_PORT=8080 backend
# 其余服务：user-service:8081 / ai-service:8082 / data-service:8083 / curriculum-service:8084
# 仓库无 mvnw，构建工具版本由 builder 镜像固定。

ARG MAVEN_IMAGE=maven:3.9.9-eclipse-temurin-17-alpine

# ---------------- builder：编译并打包为可执行 JAR ----------------
FROM ${MAVEN_IMAGE} AS builder

WORKDIR /workspace

# 依赖描述层：仅复制各模块 pom，源码变更不会击穿该层
COPY pom.xml ./
COPY common/pom.xml common/
COPY gateway-service/pom.xml gateway-service/
COPY user-service/pom.xml user-service/
COPY ai-service/pom.xml ai-service/
COPY data-service/pom.xml data-service/
COPY curriculum-service/pom.xml curriculum-service/

# 目标模块：默认网关（对外唯一入口，端口 8080）
ARG SERVICE_MODULE=gateway-service

# 源码层：其余文件由 .dockerignore 过滤（排除 target/、logs/、IDE 等）
COPY . .

# 构建说明：
# 1. 先 install 父 POM 与公共模块，目标模块才能从本地仓库完整解析 com.xjy:common（含其 parent）；
# 2. 各服务 pom 未启用 spring-boot-maven-plugin 的 repackage，故显式执行该 goal 生成可执行 JAR；
# 3. /root/.m2 使用 BuildKit 缓存挂载，跨构建复用依赖，且不写入镜像层。
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -N -Dmaven.test.skip=true install \
 && mvn -B -ntp -Dmaven.test.skip=true -pl common install \
 && mvn -B -ntp -Dmaven.test.skip=true -pl "${SERVICE_MODULE}" package spring-boot:repackage

# 产物校验（fail-fast）：必须是包含 BOOT-INF/ 的 fat JAR，否则构建立即失败
RUN set -eu; \
    jar_path="$(find "${SERVICE_MODULE}/target" -maxdepth 1 -type f -name '*.jar' | head -n 1)"; \
    test -n "${jar_path}"; \
    jar tf "${jar_path}" | grep -q '^BOOT-INF/'; \
    mkdir -p /workspace/dist; \
    cp "${jar_path}" /workspace/dist/application.jar

# ---------------- runtime：仅保留 JRE 与可执行 JAR ----------------
FROM eclipse-temurin:17.0.13_11-jre-jammy AS runtime

# 端口仅用于镜像元数据与健康检查，实际监听端口以各服务 application.yml 为准
ARG SERVICE_PORT=8080

ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    APP_PORT=${SERVICE_PORT} \
    LOG_PATH=/app/logs \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai"

WORKDIR /app

# 固定 UID/GID 的非 root 运行用户；/app/logs 对应 logback 的 LOG_PATH，/app/data 对应上传文件存储根目录
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --no-create-home --home-dir /app --shell /usr/sbin/nologin app \
 && install -d -o app -g app /app/logs /app/data

COPY --from=builder --chown=app:app /workspace/dist/application.jar /app/application.jar

USER app

EXPOSE ${SERVICE_PORT}

# 探活：/actuator/health 返回 200 视为健康；依赖不可用时端口仍可连但会返回 503，从而显式暴露
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/${APP_PORT}; printf "GET /actuator/health HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n" >&3; read -r status <&3; [[ "${status}" == *" 200 "* ]]'

ENTRYPOINT ["java", "-jar", "/app/application.jar"]
