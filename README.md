# AI 数据采集与分析工作台

一个用于笔试演示的 AI 数据采集、结构化分析、巡检与恢复工作台。当前已完成 **Spring Boot 后端**、**Vue 3 前端**、Docker 部署、真实 Live 模型重新解析验证与 Demo 视频录制；自动化测试待补充。

- GitHub：<https://github.com/ofobike/ai-data-workbench>
- 详细需求拆解：[`spec/backend-spec.md`](spec/backend-spec.md)
- 架构图、第 7 部分扩展设计：[`ARCHITECTURE.md`](ARCHITECTURE.md)
- Docker 一键部署步骤：[`DEPLOY.md`](DEPLOY.md)

## 1. 项目结构

```text
ai-data-workbench/
├── README.md                    # 根 README：启动、配置、取舍、进度、Mock/Live
├── ARCHITECTURE.md              # Mermaid 架构图 + 第 7 部分设计说明（≤2 页）
├── DEPLOY.md                    # Docker / Compose 部署步骤
├── deploy.sh                    # 一键构建、启动、健康检查、自动导入脚本
├── docker-compose.yml           # 前端 + 后端（连接宿主机已有 MySQL）
├── docker-compose.full.yml      # 前端 + 后端 + 独立 MySQL 的完整部署 override
├── spec/backend-spec.md         # 需求拆解、口径、接口与验收清单
├── backend/                     # Spring Boot + MyBatis XML + Flyway + LangChain4j
│   ├── Dockerfile               # 多阶段构建镜像
│   └── .dockerignore
├── frontend/                    # Vue 3 + Vite 前端
│   ├── Dockerfile               # Node 构建 + Nginx 运行
│   ├── nginx.conf               # 静态资源与 /api 反向代理
│   └── .dockerignore
├── data/seed-pack/              # 种子数据包及其拆分明细
└── .gitignore
```

## 2. 操作步骤

### 2.1 前置依赖

- JDK **21**
- Maven 3.9+
- MySQL 8.x（本机 Docker 容器 `langchain4j-mysql`，镜像 `mysql:8.4`）
- Node.js 22+ / npm（Vue 3 前端）

### 2.2 准备 MySQL

如果已有 `langchain4j-mysql` 容器，直接启动：

```bash
docker start langchain4j-mysql
```

没有的话可以创建：

```bash
docker run -d --name langchain4j-mysql \
  -e MYSQL_ROOT_PASSWORD=root \
  -e MYSQL_DATABASE=langchain4j \
  -p 3306:3306 \
  mysql:8.4 \
  --character-set-server=utf8mb4 \
  --collation-server=utf8mb4_unicode_ci
```

数据库需存在（使用默认数据库时可跳过）：`langchain4j`，字符集 `utf8mb4`，排序规则 `utf8mb4_unicode_ci`。

```bash
docker exec langchain4j-mysql mysql -uroot -proot \
  -e "CREATE DATABASE IF NOT EXISTS langchain4j CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

Flyway 会在后端启动时自动执行 `backend/src/main/resources/db/migration/V1__init_schema.sql`，创建 13 张业务/运行态表和 `flyway_schema_history`；无需手工建表。

### 2.3 启动后端

本机直接运行：

```bash
cd backend
mvn clean -DskipTests package
java -jar target/workbench-backend-0.1.0-SNAPSHOT.jar
```

Docker 一键部署（推荐）：

```bash
bash deploy.sh        # 使用宿主机已有 MySQL
bash deploy.sh full   # 同时启动独立 MySQL 容器
```

完整 Dockerfile、Compose 和环境变量说明见 [`DEPLOY.md`](DEPLOY.md)。

开发模式也可以直接：

```bash
cd backend
mvn spring-boot:run
```

默认使用 `dev` profile，端口 `8080`，连接 `localhost:3306/langchain4j`。

### 2.4 导入测试数据

```bash
curl -X POST http://localhost:8080/api/admin/import-seed
```

导入会先校验，再在单事务中清空旧业务表并批量写入 `seed_all.json`，重复调用不会产生重复行。也可以在库为空时通过 `APP_AUTO_IMPORT=true` 在启动时自动导入。

### 2.5 验证接口

```bash
curl http://localhost:8080/api/health
curl http://localhost:8080/api/overview
curl -X POST http://localhost:8080/api/inspections
curl 'http://localhost:8080/api/tasks?anomalyType=missing_task&size=2'
```

基线结果：应有任务 `144`，有效完成 `100`，完成率 `0.6944`，整体提及率 `0.68`；首次巡检约 `62` 条发现（具体异常数量以当前库为准）。完整 API 列表见 [`backend/README.md`](backend/README.md)。

### 2.6 启动前端

先启动后端（8080），再启动 Vite 开发服务器：

```bash
cd frontend
npm install
npm run dev
```

访问 <http://localhost:5173>。Vite 开发代理会把 `/api/**` 转发到 `http://localhost:8080`，可通过环境变量 `VITE_API_PROXY_TARGET` 调整后端地址：

```bash
VITE_API_PROXY_TARGET=http://localhost:8080 npm run dev
```

生产构建：

```bash
cd frontend
npm run build
```

Docker 部署时由 Nginx 托管 `frontend/dist`，并把 `/api/` 反向代理到后端容器；见 [`DEPLOY.md`](DEPLOY.md)。

## 3. 环境变量示例

模板位于 [`backend/.env.example`](backend/.env.example)。项目未引入 dotenv，`.env.example` 仅作为变量清单；请通过 shell、IDE 或启动脚本设置环境变量。

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev` / `prod` |
| `SERVER_PORT` | `8080` | HTTP 端口 |
| `MYSQL_HOST` / `MYSQL_PORT` | `localhost` / `3306` | MySQL 地址 |
| `MYSQL_DATABASE` | `langchain4j` | 数据库名 |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | `root` / `root` | 数据库账号，生产环境应通过环境变量覆盖 |
| `DB_POOL_MAX` / `DB_POOL_MIN` | `10` / `2`（dev），`20` / `5`（prod） | Hikari 连接池大小 |
| `LOG_DIR` | `./logs` | Logback 日志目录 |
| `APP_SEED_PATH` | `classpath:seed/seed_all.json` | 种子 JSON 路径，可改为 `file:...` |
| `APP_AUTO_IMPORT` | `false` | 库为空时启动自动导入 |
| `APP_ANALYSIS_MODE` | `mock` | `mock` 或 `live` |
| `APP_ANALYSIS_BASE_URL` | `https://api.openai.com/v1` | Live 的 OpenAI 兼容端点 |
| `APP_ANALYSIS_API_KEY` | 空 | Live 必填，Mock 忽略；不要提交真实 key |
| `APP_ANALYSIS_MODEL` | `gpt-4o-mini` | Live 模型名 |
| `APP_ANALYSIS_TIMEOUT` | `60` | Live 调用超时（秒） |
| `APP_ANALYSIS_MAX_RETRIES` | `1` | Live 最大重试次数 |

示例（Bash）：

```bash
export SPRING_PROFILES_ACTIVE=dev
export MYSQL_HOST=localhost
export MYSQL_PORT=3306
export MYSQL_DATABASE=langchain4j
export MYSQL_USERNAME=root
export MYSQL_PASSWORD=root
export APP_ANALYSIS_MODE=mock
```

Windows PowerShell 可使用 `$env:SPRING_PROFILES_ACTIVE="dev"` 等写法；不要把真实密码或 API key 写入仓库。

## 4. 技术选型与取舍

| 领域 | 选型 | 理由 | 取舍 |
| --- | --- | --- | --- |
| 后端 | Java 21 + Spring Boot 3.5.16 | 事务、校验、异步线程池、生态成熟，便于展示分层 | 比脚本型后端启动重、样板代码多 |
| 数据库 | MySQL 8.x + Docker | 已有环境；适合事务、唯一约束和 MySQL 生成列 | 不采用 SQLite；本地需先起 MySQL 容器 |
| 迁移 | Flyway 11.20.3 | 版本化 DDL，可审计、可重复部署 | 已有其他表的库需 `baseline-version=0` 兼容 |
| 数据访问 | MyBatis XML | SQL 可见、可控，resultMap 明确，符合题目要求 | XML 样板多于 JPA；复杂 SQL 需手写 |
| AI 接入 | LangChain4j 1.25.0 | 可切换 Mock 与任意 OpenAI 兼容端点 | 已用线上 OpenAI 兼容模型验证 Live 重新解析；默认仍使用 Mock 便于复现 |
| 异步 | Spring 线程池 + `analysis_jobs` 表 | 不引入 MQ 也能展示 QUEUED/RUNNING/SUCCEEDED/FAILED 状态与幂等 | 单 JVM 本地锁；多实例需要队列/租约改造 |
| 日志/追踪 | Logback + MDC traceId | 请求、SQL、异步任务可串联；中文业务日志便于排查 | Tomcat/Hikari/MyBatis 等框架日志仍为英文 |
| 配置 | Spring Profiles + 环境变量 | 简单明确，不引入配置中心 | 不使用 Nacos；多环境配置由 `application-{profile}.yml` 管理 |
| 前端 | Vue 3 + Vite | 与团队常见的 Vue 技术栈一致，轻量、构建快 | 不引入 Element Plus 等 UI 库；样式保持最简，重点在功能 |

不引入 Nacos、Redis、MQ、K8s 的理由：当前是 144 个逻辑任务的单实例 MVP，优先保证端到端可运行、数据正确和可恢复；10 万级扩展方案见 `ARCHITECTURE.md`，不提前做过度设计。

## 5. Mock / Live 切换

默认模式是 **Mock**（`application.yml` 中 `APP_ANALYSIS_MODE:mock`）：

- `MockAnswerAnalyzer` 是确定性的本地规则解析，不访问外部网络；
- 只根据本条 `raw_answer` 与 `source_url` 推导结果，`evidence_text` 取自原文，引用只用来源 URL；
- 种子数据里的 `analysis_results` 是预置种子，不代表实时模型输出。调用“重新解析”时才会走当前选择的分析器。

### 切到 Mock

```bash
APP_ANALYSIS_MODE=mock java -jar target/workbench-backend-0.1.0-SNAPSHOT.jar
```

### 切到 Live

提供真实兼容端点与 key 后重启：

```bash
export APP_ANALYSIS_MODE=live
export APP_ANALYSIS_API_KEY="<你的 API Key>"
export APP_ANALYSIS_BASE_URL="https://api.openai.com/v1"
export APP_ANALYSIS_MODEL="gpt-4o-mini"
java -jar target/workbench-backend-0.1.0-SNAPSHOT.jar
```

PowerShell：

```powershell
$env:APP_ANALYSIS_MODE="live"
$env:APP_ANALYSIS_API_KEY="<你的 API Key>"
$env:APP_ANALYSIS_BASE_URL="https://api.openai.com/v1"
$env:APP_ANALYSIS_MODEL="gpt-4o-mini"
java -jar target/workbench-backend-0.1.0-SNAPSHOT.jar
```

验证当前模式：

```bash
curl http://localhost:8080/api/health
```

返回中的 `analysisMode` 为 `MOCK` 或 `LIVE`，`modelName` 为当前模型名。Live 返回后会继续经过 `EvidenceValidator`：`evidence_text` 必须是 `raw_answer` 子串，`citation_urls` 必须为空或等于采集来源 URL；失败时 job 落库为 `FAILED`，不会写入无效证据。

> 当前进度说明：默认演示使用 Mock，健康检查和日志会明确标示模式；已在本地配置线上 OpenAI 兼容模型，完成了一次真实重新解析调用，模型输出通过了 JSON 结构、原文证据和引用来源校验。切换 Live 时按本节配置环境变量并重启即可。

## 6. 已完成 / 未完成项

### 已完成

- 后端数据接入：`seed_all.json` 校验、单事务批量导入、重复导入幂等、重启持久化。
- 总览与筛选：应有任务、有效完成、未完成、异常任务、完成率、提及率及平台/品牌/日期对比。
- 任务列表与详情：业务键、提问、最新 attempt、失败原因/尝试次数、原始回答、证据、引用、分析版本、执行历史。
- AI 分析：Mock 规则解析、LangChain4j Live 接入、已验证线上 OpenAI 兼容模型的 Live 重新解析；包含 JSON 结构校验、证据原文与引用来源校验、失败状态保留。
- 巡检与修复：10 类异常检测（缺失、采集失败、分析失败、超时/卡住、重复执行、无分析结果、无效证据、不支持引用、聚合快照不一致等），以及离线补采/恢复前后状态留痕。
- 可靠性：异步 job 状态机、`Idempotency-Key`、数据库唯一约束、活跃 job 互斥、恢复后异常 `RESOLVED`。
- 数据与工程：MySQL 8.x、MyBatis XML、Flyway 迁移、Logback 中文业务日志、请求/异步 traceId、中文校验提示、包分层。
- 前端：Vue 3 + Vite；总览与筛选、任务列表与详情、Mock/Live 状态展示、重新解析异步轮询、巡检、补采恢复、seed 一键导入、刷新后状态持久化。
- Docker 部署：后端 Dockerfile、前端 Dockerfile + Nginx 代理、Docker Compose 已有 MySQL/full 两种模式、`deploy.sh` 一键脚本。
- 文档：根 README、`ARCHITECTURE.md`（架构图 + 第 7 部分设计）、`DEPLOY.md`、`backend/README.md`、`spec/backend-spec.md`。
- Demo 视频：已录制浏览器实机操作演示（约 9 分钟，随提交材料单独提供）。

### 未完成 / 已知限制

- **真实 Live 模式依赖外部端点与网络**：本次已验证一次线上模型重新解析；不同端点、模型或网络条件下可能出现超时或证据校验失败，失败会保留为 `FAILED` job，可按 README 重试。
- **自动化测试未补齐**：当前验证以人工/命令行为主；证据校验、异常规则、幂等并发、Flyway 迁移仍需固化为单元/集成测试。
- **多实例部署未加固**：当前版本锁/job 创建锁是 JVM 本地锁，数据库唯一约束兜底；多实例需要分布式锁或数据库租约。
- **认证、多租户、10 万/天水平扩展**仅在设计文档中回答，未在本 MVP 实现。

## 7. 数据口径与核心 API

- 业务键：`task_key = asset_id|platform|business_date`，共 12 资产 × 3 平台 × 4 日期 = **144** 个逻辑任务。
- `任务执行尝试` 可以有多次，**不能按 attempt 行数计算完成量**。
- 四个状态口径：已执行（有 attempt）→ 已采集（最新 capture 合法）→ 已分析（最新分析存在）→ 有效完成（最新 attempt completed + capture 合法 + analysis 存在 + 证据是原文子串 + 引用为空或等于来源 URL）。
- 基线：有效完成 `100/144`，完成率 `0.6944`，整体提及率 `68/100 = 0.68`；巡检基线约 `62` 条发现（`57 OPEN + 5 SUPERSEDED`，覆盖 49 个任务）。

核心接口：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/health` | 健康、数据加载状态、当前 Mock/Live |
| POST | `/api/admin/import-seed` | 幂等导入种子 |
| GET | `/api/overview` | 总览与筛选 |
| GET | `/api/tasks` | 任务列表与筛选 |
| GET | `/api/tasks/{taskKey}` | 任务详情（taskKey 中的竖线需 URL 编码为 `%7C`） |
| POST | `/api/captures/{captureId}/reanalyze` | 异步重新解析，支持 `Idempotency-Key` |
| GET | `/api/jobs/{jobId}` | 查询异步 job |
| POST | `/api/inspections` | 运行巡检，可选 `asOf` |
| GET | `/api/inspections/latest` | 最近巡检结果 |
| POST | `/api/tasks/{taskKey}/recover` | 异步补采/重试 |
| GET | `/api/recovery-actions/{actionId}` | 恢复动作前后状态 |

## 8. AI 工具使用与人工检查

> 题目要求说明 AI 用于哪些环节，以及本人如何检查、测试或修改生成代码；并未要求按代码行数或百分比量化。本项目不编造精确占比，按以下实际分工记录。

**AI 工具参与环节：**

- 需求拆解、spec 结构草稿和接口字段梳理；
- 后端代码骨架、MyBatis Mapper XML、注释和文档初稿的生成/改写；
- 测试命令与验证清单建议；
- 代码审查、包分层和中文日志调整建议。

**人工复核与检查（均为本地实际执行）：**

- 审核需求口径、状态判定和证据校验规则，修正过宽/过严逻辑；
- 执行 `mvn clean -DskipTests package`，启动后端并确认 Spring Boot、MySQL、Flyway、MyBatis 正常加载；
- 实际导入 `seed_all.json`，核对 9 张表行数与基线 `144 / 100 / 44 / 49 / 0.6944 / 0.68`；
- 实际运行巡检，核对 `62` 条发现、`57 OPEN + 5 SUPERSEDED` 和异常任务数；
- 实际调用异步 reparse 与 recovery，检查 `QUEUED → SUCCEEDED`、`Idempotency-Key` 重放、结果前后状态、异常 `RESOLVED`；
- 验证请求 traceId 从入站头/MDC/响应头传播到异步线程、日志和 MyBatis SQL；
- 完成 Nacos 移除、MySQL + Flyway + MyBatis XML 切换、中文日志、包分层和注释补充，并复查无真实 key 写入仓库；
- 目前以人工验证为主，自动化测试仍是待补项。

## 9. 架构图与扩展设计

系统架构图（Mermaid）、10 万/天扩展、认证/授权/多租户/API 版本、T+2 完整性核对与幂等方案，统一放在根目录 [`ARCHITECTURE.md`](ARCHITECTURE.md)。

核心链路摘要：`Vue 3 → Vite/Nginx → REST API → Spring Boot Service → MyBatis XML → MySQL 8.4`；异步重解析/恢复通过线程池和 `analysis_jobs` 执行；AI 分析器可切换 Mock/Live；Flyway 启动自动迁移；Logback + MDC 贯穿 traceId。
