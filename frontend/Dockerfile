# syntax=docker/dockerfile:1

# 生产镜像：Vue3 + Vite 纯静态 SPA（构建产物 dist/），由非 root Nginx 托管。
# 构建上下文：frontend/（见 .dockerignore 与构建命令说明）。

ARG NODE_IMAGE=node:22-alpine

# ---------------- builder：安装依赖并构建静态产物 ----------------
FROM ${NODE_IMAGE} AS builder

WORKDIR /app

# Vite 环境变量在构建期固化进产物；默认值与 src/api/http.ts 的兜底值保持一致。
# 如需切换网关前缀/环境，构建时用 --build-arg VITE_API_BASE=... 覆盖，无法在运行时修改。
ARG VITE_API_BASE=/api/v1
ENV VITE_API_BASE=${VITE_API_BASE}

# 依赖层：仅复制依赖描述与锁文件，源码变更不会击穿该层缓存
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

# 源码层：其余文件由 .dockerignore 过滤（排除 node_modules/dist/.env 等）
COPY . .
RUN npm run build

# ---------------- runtime：仅保留静态产物与站点配置 ----------------
FROM nginxinc/nginx-unprivileged:1.27-alpine AS runtime

# 站点配置（SPA history 回退、静态资源缓存、安全响应头）
COPY nginx.conf /etc/nginx/conf.d/default.conf

# 仅复制构建产物，不包含源码、node_modules、构建工具链
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz >/dev/null || exit 1

# 基础镜像已内置 ENTRYPOINT ["/docker-entrypoint.sh"]、CMD ["nginx", "-g", "daemon off;"]
# 且默认以 UID 101（nginx）非 root 运行，此处不再切换 USER 或覆盖启动命令。
