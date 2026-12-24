# 部署说明（Docker / Docker Compose）

本项目提供：

- `backend/Dockerfile`：多阶段构建，容器内使用 Maven + JDK 21 编译，运行时使用 JRE 21
- `docker-compose.yml`：后端连接**宿主机已有 MySQL**（适合当前 Docker 中已运行 `langchain4j-mysql` 的场景）
- `docker-compose.full.yml`：附加独立 MySQL 服务，适合全新环境一键启动
- `deploy.sh`：先构建再启动，等待健康检查，并在空库时自动导入种子数据

> 首次构建会下载 `maven:3.9.9-eclipse-temurin-21`、`eclipse-temurin:21-jre` 和 Maven 依赖，需要网络；后续有 Docker 缓存会快很多。

## 1. 前置条件

- Docker Desktop / Docker Engine
- Docker Compose v2（使用 `docker compose` 命令）
- 宿主机 Docker 已运行 MySQL 8.x（如本机的 `langchain4j-mysql`，或使用 `bash deploy.sh full` 自动创建）

检查 Docker 和 Compose：

```bash
docker version
docker compose version
```

### 已有 MySQL 场景

确认容器在运行：

```bash
docker ps --filter name=langchain4j-mysql
```

如果容器已存在但未启动：

```bash
docker start langchain4j-mysql
```

确认数据库 `langchain4j` 已创建（首次使用可执行）：

```bash
docker exec langchain4j-mysql mysql -uroot -proot \
  -e "CREATE DATABASE IF NOT EXISTS langchain4j CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

Flyway 会在后端启动时自动创建 13 张业务/运行态表，不需要手工执行建表 SQL。

## 2. 一键部署（推荐：使用已有 MySQL）

在项目根目录执行：

```bash
bash deploy.sh
```

等价于：

```bash
docker compose up -d --build
```

脚本会：

1. 构建 `ai-data-workbench-backend:latest`
2. 启动容器 `ai-data-workbench-backend`
3. 通过 `host.docker.internal:3306` 连接宿主机 MySQL 的 `langchain4j` 库
4. 轮询 `/api/health`，等待后端与 Flyway 完成启动
5. 如果 `dataLoaded=false`，调用 `POST /api/admin/import-seed` 自动导入种子数据
6. 输出健康检查和总览结果

默认访问地址：<http://localhost:8080>。如果 8080 被占用，可设置宿主机端口：

```bash
SERVER_PORT=18080 bash deploy.sh
```

Windows PowerShell 可直接用 Compose 命令启动：

```powershell
docker compose up -d --build
```

然后查看健康检查：

```powershell
curl.exe http://localhost:8080/api/health
```

## 3. 一键部署（全新环境：自动启动 MySQL）

没有现成 MySQL 时，使用 full 模式：

```bash
bash deploy.sh full
```

等价于：

```bash
docker compose -f docker-compose.yml -f docker-compose.full.yml up -d --build
```

说明：

- 自动创建 MySQL 容器 `ai-data-workbench-mysql`（`mysql:8.4`）
- 数据库名默认 `langchain4j`
- 为避免与宿主机已有 MySQL 的 3306 冲突，MySQL 映射到宿主机 **3307**；后端容器通过内部网络连接 `mysql:3306`
- 数据保存在 Docker volume `mysql-data`
- 后端启动后 Flyway 自动迁移，空库时自动导入种子数据

如有端口冲突可覆盖：

```bash
MYSQL_HOST_PORT=3308 SERVER_PORT=18080 bash deploy.sh full
```

## 4. 不使用 Compose 的 Dockerfile 手动构建/运行

构建镜像（构建上下文是 `backend/`）：

```bash
docker build -t ai-data-workbench-backend:latest ./backend
```

连接宿主机已有 MySQL 启动：

```bash
docker run -d \
  --name ai-data-workbench-backend \
  --restart unless-stopped \
  -p 8080:8080 \
  --add-host=host.docker.internal:host-gateway \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e MYSQL_HOST=host.docker.internal \
  -e MYSQL_PORT=3306 \
  -e MYSQL_DATABASE=langchain4j \
  -e MYSQL_USERNAME=root \
  -e MYSQL_PASSWORD=root \
  -e APP_ANALYSIS_MODE=mock \
  -e APP_AUTO_IMPORT=true \
  -v ai-workbench-logs:/app/logs \
  ai-data-workbench-backend:latest
```

Windows PowerShell 可将 `\` 换成 `` ` `` 或合并成一行。容器内应用监听 8080，日志写入 `/app/logs`。

## 5. 配置环境变量（含 Mock / Live）

Compose 支持项目根目录 `.env`（不要提交到 Git，`.gitignore` 已忽略 `.env`）。示例：

```dotenv
# 已有 MySQL 模式（full 模式内部会自动覆盖为 mysql:3306）
MYSQL_HOST=host.docker.internal
MYSQL_PORT=3306
MYSQL_DATABASE=langchain4j
MYSQL_USERNAME=root
MYSQL_PASSWORD=root

# 宿主机端口
SERVER_PORT=8080

# 默认 Mock；切 Live 时填写真实 key 并改成 live
APP_ANALYSIS_MODE=mock
APP_ANALYSIS_BASE_URL=https://api.openai.com/v1
APP_ANALYSIS_API_KEY=
APP_ANALYSIS_MODEL=gpt-4o-mini

# 空库启动时自动导入 seed
APP_AUTO_IMPORT=true
```

### 切换 Live 模式

在 `.env` 中设置：

```dotenv
APP_ANALYSIS_MODE=live
APP_ANALYSIS_API_KEY=sk-你的真实key
APP_ANALYSIS_BASE_URL=https://api.openai.com/v1
APP_ANALYSIS_MODEL=gpt-4o-mini
```

然后重建并重启容器：

```bash
docker compose up -d
```

验证当前模式：

```bash
curl -s http://localhost:8080/api/health
```

返回中 `data.analysisMode` 为 `MOCK` 或 `LIVE`。Live 失败时异步 job 会落库为 `FAILED`，不会写入证据不可追溯的结果。不要把真实 key 写进 `docker-compose.yml`、`Dockerfile` 或 Git 仓库。

## 6. 验证部署

查看健康检查和总览：

```bash
curl -s http://localhost:8080/api/health
curl -s http://localhost:8080/api/overview
```

如果第一次启动没有自动导入，手动调用幂等导入接口：

```bash
curl -X POST http://localhost:8080/api/admin/import-seed
```

运行一次巡检：

```bash
curl -X POST http://localhost:8080/api/inspections
```

预期基线（导入后）：应有任务 `144`，有效完成 `100`，完成率 `0.6944`，整体提及率 `0.68`。

## 7. 日志、停止与重建

查看后端日志：

```bash
docker compose logs -f backend
```

查看容器状态：

```bash
docker compose ps
```

停止服务（保留 MySQL 数据卷）：

```bash
docker compose down
```

full 模式停止并删除 MySQL 数据卷（谨慎：会清空数据库）：

```bash
docker compose -f docker-compose.yml -f docker-compose.full.yml down -v
```

修改代码后重建：

```bash
bash deploy.sh
# 或
docker compose up -d --build
```

## 8. 常见问题

1. **容器启动后连不上 MySQL**
   - 确认宿主机 MySQL 容器正在运行且端口映射到 3306；
   - 确认 `MYSQL_HOST`、`MYSQL_PORT`、`MYSQL_PASSWORD` 正确；
   - `docker compose logs backend` 查看 Flyway/连接错误；
   - 首次使用需先创建 `langchain4j` 数据库。

2. **8080 或 3307 端口被占用**
   - 已有 MySQL 模式：`SERVER_PORT=18080 bash deploy.sh`
   - full 模式：`SERVER_PORT=18080 MYSQL_HOST_PORT=3308 bash deploy.sh full`

3. **首次构建卡在下载 Maven/基础镜像**
   - 检查 Docker 是否能访问镜像仓库和 Maven 中央仓库；
   - 也可以先在本机 `cd backend && mvn clean -DskipTests package` 确认代码构建无误，再重试 Docker 构建。

4. **已有数据库不想被清空**
   - `import-seed` 是显式幂等重置接口，只有手动调用才会清空业务/运行态表；
   - 自动导入只在 `expected_tasks` 为空时触发，不会覆盖已有数据。

5. **Windows 无法执行 `bash deploy.sh`**
   - 使用 Git Bash 执行，或直接使用 `docker compose up -d --build`；
   - PowerShell 中 `curl` 建议用 `curl.exe`。
