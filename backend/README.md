# AI 数据采集与分析工作台 · 后端

Spring Boot 3.5.16 + Java 21 + **MySQL 8.x** + **MyBatis XML** + **Flyway** + LangChain4j 1.25.0 + Logback。
完整需求拆解、数据口径、接口契约与异常判定规则见 [`../spec/backend-spec.md`](../spec/backend-spec.md)。

## 1. 本地依赖

本机 Docker 已部署 MySQL：

- 容器：`langchain4j-mysql`（mysql:8.4）
- 地址：`localhost:3306`
- 数据库：`langchain4j`（UTF-8 `utf8mb4_unicode_ci`）
- 默认账号：`root / root`

数据库需提前存在：

```sql
CREATE DATABASE IF NOT EXISTS langchain4j CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

表结构由 **Flyway** 管理，脚本位于 `src/main/resources/db/migration/`：

- `V1__init_schema.sql`：初始化 13 张业务/运行态表与索引
- 启动时 Flyway 自动迁移；`flyway_schema_history` 记录版本
- 目标库可能已有其他表（例如 `chat_message`），因此配置了 `baseline-on-migrate=true` + `baseline-version=0`：
  非空库首次启动会记录 baseline 0，再执行 V1；空库直接执行 V1
- 后续结构变更请新增 `V2__xxx.sql`，不要修改已执行过的迁移

## 2. 运行

前置：JDK 17+（推荐 21）、Maven 3.9+。

```bash
cd backend
mvn clean -DskipTests package
java -jar target/workbench-backend-0.1.0-SNAPSHOT.jar
```

开发模式：

```bash
cd backend
mvn spring-boot:run
```

默认 `SPRING_PROFILES_ACTIVE=dev`、端口 `8080`。`application-dev.yml` 使用：

```yaml
spring:
  datasource:
    url: jdbc:mysql://${MYSQL_HOST:localhost}:${MYSQL_PORT:3306}/${MYSQL_DATABASE:langchain4j}?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true
    driver-class-name: com.mysql.cj.jdbc.Driver
    username: ${MYSQL_USERNAME:root}
    password: ${MYSQL_PASSWORD:root}
```

本地环境配置：

- `dev`（默认）：`application-dev.yml`，Hikari 连接池 `maximum-pool-size=10`、`minimum-idle=2`
- `prod`：`application-prod.yml`，连接池 `20/5`，通过环境变量注入数据库账号密码
- 切换：`SPRING_PROFILES_ACTIVE=prod`；不使用配置中心

### 加载测试数据

```bash
curl -X POST http://localhost:8080/api/admin/import-seed
```

导入器读取打包在 `src/main/resources/seed/seed_all.json` 的种子数据，先校验再在单事务中清空并重写业务表，重复调用不会产生重复行；同时清空巡检、job、恢复记录等运行态表。也可以启动时自动导入（仅在库为空时执行）：

```bash
APP_AUTO_IMPORT=true java -jar target/workbench-backend-0.1.0-SNAPSHOT.jar
```

## 3. 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev` / `prod` |
| `SERVER_PORT` | `8080` | HTTP 端口 |
| `MYSQL_HOST` / `MYSQL_PORT` | `localhost` / `3306` | MySQL 地址 |
| `MYSQL_DATABASE` | `langchain4j` | 数据库名 |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | `root` / `root` | 数据库账号 |
| `DB_POOL_MAX` / `DB_POOL_MIN` | `10` / `2`（dev） | Hikari 连接池大小 |
| `LOG_DIR` | `./logs` | Logback 文件目录 |
| `APP_SEED_PATH` | `classpath:seed/seed_all.json` | 种子 JSON，可改为 `file:...` |
| `APP_AUTO_IMPORT` | `false` | 启动时若库为空自动导入 |
| `APP_ANALYSIS_MODE` | `mock` | `mock` 或 `live` |
| `APP_ANALYSIS_BASE_URL` | `https://api.openai.com/v1` | Live OpenAI 兼容端点 |
| `APP_ANALYSIS_API_KEY` | 空 | Live 必填；Mock 忽略 |
| `APP_ANALYSIS_MODEL` | `gpt-4o-mini` | Live 模型名 |
| `APP_ANALYSIS_TIMEOUT` / `APP_ANALYSIS_MAX_RETRIES` | `60` / `1` | Live 超时与重试 |

模板见 `backend/.env.example`。

## 4. MyBatis XML 数据访问

- 依赖：`org.mybatis.spring.boot:mybatis-spring-boot-starter:3.0.5`
- Mapper 接口：`com.trendee.workbench.mapper.*`，由 `@MapperScan("com.trendee.workbench.mapper")` 注册
- SQL 与 resultMap 全部在 XML 中：

```text
backend/src/main/resources/mapper/
├── SeedMapper.xml          清空表、9 张种子表多行批量插入、count 查询
├── TaskQueryMapper.xml     任务事实只读查询（8 个 resultMap）
├── JobMapper.xml           analysis_jobs / recovery_actions 读写
├── TaskMutationMapper.xml  attempt / capture / analysis_result 写入与序号查询
└── InspectionMapper.xml    inspection_runs / inspection_anomalies 读写与异常解决
```

- Java record 行模型使用 `<constructor>` + `<arg>` 显式映射，避免依赖字段名自动映射
- `analysis_results.citation_urls` / `risk_flags` 通过 `JacksonStringListTypeHandler` 在 MySQL TEXT 与 `List<String>` 之间转换
- 旧 `JdbcClient` / `JdbcTemplate` Repository 类已全部移除，项目中不再有手写 JDBC SQL
- 种子导入使用 `<foreach>` 多行 INSERT，配合 JDBC `rewriteBatchedStatements=true` 提高导入速度
- 事务仍由 Spring `TransactionTemplate` / `DataSourceTransactionManager` 管理，Mapper 自动参与事务

## 5. Flyway 数据库脚本

- 依赖：`flyway-core` + `flyway-mysql`（Flyway 11.20.3，支持 MySQL 8.4）
- 配置（`application.yml`）：

```yaml
spring:
  flyway:
    enabled: true
    locations: classpath:db/migration
    baseline-on-migrate: true
    baseline-version: 0
    baseline-description: baseline for pre-existing non-workbench tables
    validate-on-migrate: true
    out-of-order: false
```

- 不再使用 `spring.sql.init` / `schema.sql`；所有 DDL 只通过 Flyway 版本脚本执行
- MyBatis Mapper XML 只包含 DML/SELECT，不包含建表语句

## 6. 日志（Logback）

配置文件：`src/main/resources/logback-spring.xml`。

- 控制台：带颜色的开发日志
- 全量文件：`${LOG_DIR}/ai-data-workbench.log`，按天 + 20MB 滚动压缩（`.gz`），保留 14 天，总上限 500MB
- 错误文件：`${LOG_DIR}/ai-data-workbench-error.log`，仅 ERROR 级别，保留 30 天，总上限 200MB
- 应用自身的业务日志、请求摘要、异步任务、校验与异常提示均为中文（Tomcat/Hikari/Flyway/MyBatis SQL 等框架日志仍由组件输出英文）
- 日志格式包含 `%X{traceId}`，与 `TraceIdFilter` 写入的 `X-Trace-Id` 响应头及 `ApiResponse.traceId` 对应
- 请求追踪规则：
  - 上游可传入 `X-Trace-Id` 或 `X-Request-Id`（仅接受 `[A-Za-z0-9._-]{1,64}`），否则生成 12 位短 UUID
  - 每个请求在日志中输出 `HTTP {method} {uri} -> status=... durationMs=...`，并带同一 traceId
  - 响应头返回 `X-Trace-Id`，响应体 `traceId` 字段与日志 MDC 中 traceId 一致
  - 异步 reparse/recover 通过 `MdcTaskDecorator` 继承提交线程的 traceId，异步日志可与触发请求串联
- `dev` profile 下 `com.trendee.workbench=DEBUG`（含 Mapper SQL）；`prod` 下 INFO
- 启动日志 `StartupReporter` 输出当前 profile、分析模式、模型名、日志目录

## 7. 数据口径（详见 spec）

- 应有任务：`expected_tasks`，基线 `144`；业务键 `asset_id|platform|business_date`。
- 已执行：至少一条 `task_attempts`。
- 已采集：最新 `collection_records` 存在且 `payload_valid = true`。
- 已分析：最新采集存在且存在 `analysis_results`。
- 有效完成：最新 attempt `completed` + 最新 capture 合法 + 最新 analysis 存在 + `evidence_text` 是 `raw_answer` 子串 + `citation_urls` 为空或全部等于 capture 的 `source_url`（空数组允许，用于未提及场景）。
- 基线：有效完成 `100 / 144`（完成率 `0.6944`），整体提及率 `68 / 100 = 0.68`。
- 提及率分母固定为有效完成数；`anomalyTasks` 为存在 OPEN 异常的任务去重数（可与有效完成重叠，例如重复执行但结果有效）。

## 8. 主要 API

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/health` | 健康状态、数据是否加载、当前 Mock/Live、当前 profile |
| POST | `/api/admin/import-seed` | 幂等导入内置 seed（MyBatis 批量写入） |
| GET | `/api/meta/dimensions` | 品牌/资产/平台/日期筛选项 |
| GET | `/api/overview` | 总览指标；支持 `brandId`、`assetId`、`platform`、`date` |
| GET | `/api/tasks` | 任务分页/筛选：`brandId`、`assetId`、`platform`、`date`、`valid`、`latestState`、`anomalyType`、`q`、`page`、`size` |
| GET | `/api/tasks/{taskKey}` | 详情：原始回答、证据、引用、分析版本、attempt 历史、恢复记录；`taskKey` 需 URL 编码 `|` 为 `%7C` |
| POST | `/api/captures/{captureId}/reanalyze` | 异步重新解析；支持 `Idempotency-Key` 头，返回 202 与 job |
| GET | `/api/jobs/{jobId}` | 查询异步 job 状态（QUEUED/RUNNING/SUCCEEDED/FAILED） |
| POST | `/api/inspections` | 运行巡检；可选 `asOf=2026-10-13T12:00` |
| GET | `/api/inspections/latest` | 最近一次巡检结果与异常明细 |
| GET | `/api/inspections/{runId}` | 指定巡检结果 |
| POST | `/api/tasks/{taskKey}/recover` | 异步补采/重试；可选 `anomalyId` 与 `Idempotency-Key` |
| GET | `/api/recovery-actions/{actionId}` | 恢复动作前后状态 |

快速验证：

```bash
curl -s http://localhost:8080/api/health
curl -s -X POST http://localhost:8080/api/admin/import-seed
curl -s http://localhost:8080/api/overview
curl -s -X POST http://localhost:8080/api/inspections
curl -s 'http://localhost:8080/api/tasks?anomalyType=missing_task&size=2'
```

## 9. 数据库约束与幂等

- MySQL 不支持部分唯一索引：`analysis_jobs` 通过两个 STORED 生成列 + 唯一索引实现活跃任务互斥：
  - `active_reparse_capture`：仅 `REPARSE + QUEUED/RUNNING` 取 `capture_id`，其余为 NULL
  - `active_recovery_task`：仅 `RECOVERY + QUEUED/RUNNING` 取 `task_key`，其余为 NULL
  - `request_id` 唯一索引支持 `Idempotency-Key`；MySQL 允许多个 NULL
- 同一 capture 存在活跃 reparse job 时返回原 job；`Idempotency-Key` 重放返回原 job，不同 capture 复用同一 key 返回 400。
- `recover` 使用 `recovery_fixtures` 生成新 attempt（queued → running → completed/failed）与新 capture，再解析；记录 `before_state_json` / `after_state_json`，成功后把最近一次巡检中该 task 的 OPEN 异常标记 `RESOLVED`。已有效完成且已恢复过的 task 再次调用返回原 action，不新增 attempt。
- `duplicate_attempt` 仅在出现 `REPLAY_DUPLICATE` / `CONCURRENT_ATTEMPT` 或多个 active attempt 时判定，合法补采重试不会误报。
- 其他唯一约束：`expected_tasks.task_key` PK、`task_attempts UNIQUE(task_key, attempt_no)`、`analysis_results UNIQUE(task_key, result_version)`。

## 10. 代码注释与包分层

包结构：

```text
com.trendee.workbench
├── common/      ApiResponse（统一响应包装）
├── exception/   GlobalExceptionHandler、NotFoundException、BadRequestException、AnalysisException
├── util/        TimeUtil（统一时间格式与解析）
├── web/         TraceIdFilter（请求 traceId）、MdcTaskDecorator（异步 MDC 传播）
├── config/      AppProperties、AsyncConfig、WebConfig、AnalysisConfig、StartupReporter、SeedAutoImportRunner
├── model/       SeedModels、TaskEvaluation、AnomalyCandidate、TaskFilter、各类枚举
├── mapper/      SeedMapper、TaskQueryMapper、JobMapper、TaskMutationMapper、InspectionMapper
├── mybatis/     JacksonStringListTypeHandler
├── service/     SeedImportService、SeedValidator、OverviewService、TaskQueryService、
│                TaskFactService、EvidenceValidator、AnomalyDetector、ViewMapper、
│                AnalysisResultWriter、AnalysisJobService、InspectionService、RecoveryService
│                └── analysis/ AnswerAnalyzer（Mock / Live）
├── controller/  AdminController、OverviewController、TaskController、AnalysisController、
│                InspectionController、RecoveryController
└── dto/         ApiDtos
```

- 注释只写业务口径、状态机、幂等、证据校验、线程池取消等非显而易见的逻辑；DTO、Controller、Mapper 方法名能说明清楚的就不再重复写 Javadoc。
- Service 里的复杂流程保留 `// 1. ...`、`// 2. ...` 步骤注释，比如种子导入、巡检、异步重解析和恢复；普通方法只留关键说明。
- Mapper XML 保留关键 resultMap / 复杂 SQL / CAS / 生成列相关注释；Flyway V1、`application*.yml`、`logback-spring.xml` 保留必要配置说明。
- 改动逻辑时顺手同步注释，避免把实现细节写成过期的说明。

## 11. 当前进度

- 已实现：MySQL + Flyway 迁移、MyBatis XML 数据访问（全量 SQL 注释）、seed 校验与批量幂等导入、总览/筛选/任务列表/详情、Mock/Live 分析器（LangChain4j）、异步重解析、巡检（10 类异常 + 聚合快照核对）、离线补采/恢复、前后状态与幂等、Logback 滚动日志、全链路请求 traceId（入站头/MDC/响应头/异步传播/请求摘要日志）、代码注释、`Dockerfile` + Docker Compose 一键部署（见根目录 `DEPLOY.md`）。
- 根目录文档已补充：[README](../README.md)（操作步骤、环境变量、选型、Mock/Live、AI 使用说明）、[ARCHITECTURE.md](../ARCHITECTURE.md)（架构图与第 7 部分设计）。
- 前端已完成：`frontend/`（Vue 3 + Vite），对接本后端全部 API，并通过 Dockerfile + Nginx 纳入 Compose 部署；运行说明见根目录 `README.md`。
- 待实现：Demo 视频、真实 Live 密钥演示（当前默认 Mock）、自动化测试。
