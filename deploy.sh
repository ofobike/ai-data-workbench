#!/usr/bin/env bash
# 一键部署脚本：
#   bash deploy.sh          -> 使用宿主机已有 MySQL（默认）
#   bash deploy.sh full     -> 同时启动独立的 compose MySQL（宿主端口默认 3307）
set -euo pipefail

cd "$(dirname "$0")"

MODE="${1:-existing}"
PORT="${SERVER_PORT:-8080}"
FRONTEND_PORT="${FRONTEND_PORT:-5173}"
COMPOSE_ARGS=(-f docker-compose.yml)

if ! command -v docker >/dev/null 2>&1; then
  echo "未找到 docker，请先安装 Docker Desktop 或 Docker Engine。" >&2
  exit 1
fi

if ! docker compose version >/dev/null 2>&1; then
  echo "未找到 docker compose 插件，请启用 Docker Compose v2。" >&2
  exit 1
fi

if [ "$MODE" = "full" ]; then
  COMPOSE_ARGS+=(-f docker-compose.full.yml)
  echo "模式：full（启动独立 MySQL + 后端）"
elif [ "$MODE" = "existing" ]; then
  echo "模式：existing（后端连接宿主机已有 MySQL）"
else
  echo "用法：bash deploy.sh [existing|full]" >&2
  exit 2
fi

docker compose "${COMPOSE_ARGS[@]}" up -d --build

echo "等待后端健康检查 http://localhost:${PORT}/api/health ..."
HEALTH=""
for _ in $(seq 1 60); do
  if HEALTH="$(curl -fsS "http://localhost:${PORT}/api/health" 2>/dev/null)"; then
    break
  fi
  sleep 2
done

if [ -z "$HEALTH" ]; then
  echo "后端未在预期时间内通过健康检查，最近日志如下：" >&2
  docker compose "${COMPOSE_ARGS[@]}" logs --tail=120 backend >&2 || true
  exit 1
fi

# 若数据库尚无种子数据，调用幂等导入接口。APP_AUTO_IMPORT=true 通常已自动导入。
if printf '%s' "$HEALTH" | grep -q '"dataLoaded":false'; then
  echo "检测到尚无种子数据，正在导入 seed_all.json ..."
  curl -fsS -X POST "http://localhost:${PORT}/api/admin/import-seed" >/dev/null
fi

echo "健康检查通过："
curl -fsS "http://localhost:${PORT}/api/health"
echo
echo "总览："
curl -fsS "http://localhost:${PORT}/api/overview"
echo
echo "等待前端 http://localhost:${FRONTEND_PORT}/ ..."
FRONTEND_OK=""
for _ in $(seq 1 30); do
  if curl -fsS "http://localhost:${FRONTEND_PORT}/" >/dev/null 2>&1; then
    FRONTEND_OK=1
    break
  fi
  sleep 1
done
if [ -z "$FRONTEND_OK" ]; then
  echo "前端未在预期时间内启动，最近日志如下：" >&2
  docker compose "${COMPOSE_ARGS[@]}" logs --tail=80 frontend >&2 || true
  exit 1
fi
echo "后端：http://localhost:${PORT}"
echo "前端：http://localhost:${FRONTEND_PORT}"
echo "部署完成。查看日志：docker compose ${COMPOSE_ARGS[*]} logs -f backend frontend"
