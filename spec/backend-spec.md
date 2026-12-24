# AI 数据采集与分析工作台 · 需求拆解与后端 Spec

## 1. 目标与范围

交付一个可在浏览器操作的全栈 MVP，核心链路：

```text
加载 seed_all.json → 查询总览/任务 → 对原始回答异步重新解析
→ 运行巡检识别异常 → 对异常任务异步补采/重试 → 展示前后状态并持久化
```

评分优先级：端到端运行 > 数据与状态正确 > 故障恢复 > 页面美观。

本轮范围：需求拆解、数据口径、数据库设计、Spring Boot + LangChain4j 后端骨架与核心 API。
不在本轮编码范围：Vue 前端、真实第三方 AI 平台采集、实际认证/多租户实现、10 万级任务扩展实现（只写设计说明）。

## 2. 技术选型

| 项 | 选型 |
| --- | --- |
| 语言/JDK | Java 21（Spring Boot 3.5.16 支持）；本机默认 Java 25 也可运行 |
| 后端 | Spring Boot 3.5.16、Spring Web、**MyBatis 3.0.5（XML Mapper）**、Bean Validation |
| 数据库 | MySQL 8.x（本地 Docker 容器 `langchain4j-mysql`，数据库 `langchain4j`），HikariCP 连接池，**Flyway 11.20.3** 管理迁移 |
| 配置方式 | 本地 Spring Profiles：`dev`（默认）/`prod`，使用 `application-{profile}.yml`；不引入配置中心 |
| 多环境 | `SPRING_PROFILES_ACTIVE` 切换 `dev` / `prod` |
| 日志 | Logback：`logback-spring.xml`，控制台 + 按天/大小滚动文件 `logs/ai-data-workbench.log`、独立错误日志 `ai-data-workbench-error.log` |
| AI | LangChain4j 1.25.0 (`langchain4j-open-ai`)，通过 OpenAI 兼容协议接 Live；Mock 模式零密钥可运行 |
| 构建 | Maven 3.9.x |
| 前端 | 后续 Vue 3 + Vite + Axios（本 spec 定义接口契约） |

Spring Boot + LangChain4j 可行：LangChain4j 是独立库，不依赖 Spring Boot 版本；Live 模式使用
`OpenAiChatModel.builder().baseUrl(...).apiKey(...).modelName(...)`，支持任意 OpenAI 兼容端点。
Mock/Live 通过 `app.analysis.mode` 切换。

### 2.1 多环境、MyBatis 与 Flyway

- 默认 `SPRING_PROFILES_ACTIVE=dev`，配置文件为 `application.yml` + `application-dev.yml` / `application-prod.yml`；不引入任何配置中心。
- 数据访问：MyBatis Mapper 接口位于 `com.trendee.workbench.mapper`，SQL 与 resultMap 全部在 `backend/src/main/resources/mapper/*.xml`；不使用 JdbcClient/JdbcTemplate/自定义 JDBC Repository。
- Java record 行模型通过 `<constructor>` + `<arg>` 显式映射；`citation_urls`/`risk_flags` 使用 `JacksonStringListTypeHandler` 在 TEXT 与 `List<String>` 间转换。
- 种子导入使用 MyBatis `<foreach>` 多行 INSERT 批量写入，配合 JDBC `rewriteBatchedStatements=true`。
- 数据库迁移：Flyway 脚本位于 `backend/src/main/resources/db/migration/`，`V1__init_schema.sql` 初始化全部表；已移除 `spring.sql.init` 与 `schema.sql`。
- 由于目标库可能有其他业务表，配置 `baseline-on-migrate=true` + `baseline-version=0`：非空库先记录基线 0 再执行 V1，空库直接从 V1 开始。
- 日志：`logback-spring.xml` 同时输出控制台、`logs/ai-data-workbench.log`（全量，20MB/天滚动）与 `logs/ai-data-workbench-error.log`（ERROR），日志行包含请求 traceId；应用自身的日志与异常提示使用中文，框架组件日志保持组件原文。
- 请求追踪：`TraceIdFilter` 优先复用入站 `X-Trace-Id`/`X-Request-Id`（校验字符集与长度），否则生成 12 位 UUID；写入 MDC、响应头 `X-Trace-Id` 与 `ApiResponse.traceId`，并记录 method/uri/status/duration；异步线程通过 `MdcTaskDecorator` 继承 traceId；`MdcTaskDecorator` 在无请求上下文时生成 `async-xxxx` 追踪号。
- MyBatis 注释：Mapper 接口方法名能说明用途的不再写重复 Javadoc；注释重点放在 XML 的 resultMap、复杂 SQL、CAS 更新和生成列索引上；`JacksonStringListTypeHandler` 说明 TEXT ↔ List 转换与异常处理。
- Service 逻辑注释：`SeedImportService`、`SeedValidator`、`OverviewService`、`TaskQueryService`、`TaskFactService`、`EvidenceValidator`、`AnomalyDetector`、`AnalysisJobService`、`RecoveryService`、`InspectionService`、`AnalysisResultWriter`、Mock/Live Analyzer 的关键方法使用 `// 1. ...` 到 `// N. ...` 编号注释。

## 3. 数据基线（seed_all.json）

原始数据：3 品牌、9 产品（12 资产）、12 意图、3 平台、4 业务日期。
`task_key = asset_id | platform | business_date`，应有任务 `12 × 3 × 4 = 144`。

| 表 | 行数 | 说明 |
| --- | ---: | --- |
| connectors | 3 | 离线回放来源 |
| assets | 12 | 3 brand + 9 product |
| intents | 12 | Brand / Market / Competitive Intent |
| expected_tasks | 144 | 业务唯一键 `task_key` |
| task_attempts | 140 | 132 个 task 有记录，8 个 task 有 2 条 attempt；`attempt_id` 是执行主键，不是业务键 |
| collection_records | 123 | 118 个 task 有采集记录，5 个 task 重复采集 |
| analysis_results | 106 | 101 个 task 有分析结果，5 个 task 有 2 个版本 |
| metric_snapshots | 36 | 3 品牌 × 3 平台 × 4 日期 |
| recovery_fixtures | 43 | 覆盖 43 个异常 task 的离线补采输入 |

### 3.1 四个状态的口径（必须写入 README）

- **已执行**：`expected_tasks` 中该 task 至少存在 1 条 `task_attempts`。基线 = **132 / 144**。
- **已采集**：存在 `collection_records`，`payload_valid = true` 且 `source_url` 非空。基线 = **118 / 144**。
- **已分析**：存在至少 1 条 `analysis_results`，且能关联到该 task 的 capture。基线 = **101 / 144**。
- **有效完成**：满足以下全部条件。基线 = **100 / 144**（完成率 69.44%，整体提及率 68/100 = 68%）。
  1. 最新 attempt（`attempt_no` 最大）状态为 `completed`；
  2. 最新 capture（`captured_at` 最大）存在且 `payload_valid = true`；
  3. 最新 analysis（`result_version` 最大）存在；
  4. `evidence_text` 非空且是 `raw_answer` 的子串；
  5. `citation_urls` 为空（允许无引用，例如未提及品牌），或每个 URL 都等于该 capture 的 `source_url`。

不要按 `task_attempts` 行数统计完成量：140 行 attempt 只覆盖 132 个 task，109 条 completed 行只对应 104 个最新 completed task。

### 3.2 最新记录选择规则

| 数据 | 最新记录 |
| --- | --- |
| attempt | `ORDER BY attempt_no DESC, queued_at DESC, attempt_id DESC` |
| capture | `ORDER BY captured_at DESC, capture_id DESC` |
| analysis | `ORDER BY result_version DESC, analyzed_at DESC, result_id DESC` |

## 4. 巡检异常模型

一次巡检同时产出 task 级异常和结果/报表级异常。保存巡检 run 与异常明细，支持查询和恢复留痕。
`details_json` 保存证据（如 attempt_id、result_id、snapshot 差值）。已被更新版本取代的异常标记 `SUPERSEDED`，不计入有效完成判定，但保留审计记录。

| anomaly_type | 判定 | 基线数量 | 级别 |
| --- | --- | ---: | --- |
| `missing_task` | 无任何 attempt | 12 | HIGH |
| `collection_failed` | 最新 attempt.state = `collection_failed` | 8 | HIGH |
| `analysis_failed` | 最新 attempt.state = `analysis_failed` | 8 | HIGH |
| `running_stale` | 最新 attempt.state = `running` 且 asOf 超过 `analysis_due_at` | 6 | HIGH |
| `queued_stale` | 最新 attempt.state = `queued` 且 asOf 超过 `analysis_due_at` | 6 | HIGH |
| `completed_without_result` | 最新 attempt `completed`，capture 存在，但无 analysis | 3 | HIGH |
| `duplicate_attempt` | 同一 task_key 的 attempt 数 > 1，且出现重复/并发信号（`REPLAY_DUPLICATE`、`CONCURRENT_ATTEMPT` 或多个 active attempt）；合法补采重试不误报 | 8 | MEDIUM（与其它异常可重叠） |
| `invalid_evidence` | 某条 analysis 的 `evidence_text` 非 `raw_answer` 子串 | 4 条结果 | HIGH；4 条均已被 result_version=2 取代，标记 SUPERSEDED |
| `unsupported_citation` | 某条 analysis 存在非空 `citation_urls` 且 URL 不为 capture.source_url | 2 条结果 | HIGH；1 条最新有效（B002\|Gemini\|2026-10-10），1 条已取代 |
| `aggregate_inconsistency` | `metric_snapshots.expected_tasks`、`reported_completed` 或 `reported_mention_rate` 与明细重算不一致（提及率分母 = 有效完成数） | 5 | MEDIUM |

巡检需要支持 `asOf` 参数（ISO 时间），默认当前时间。只有 `asOf` 超过 `analysis_due_at` 的 running/queued 才判为 stale；在 T+2 12:00 前仍处于 running/queued 的任务视为“尚未交付”，不误报为超时。
`effectiveCompleted` 以最新有效结果为准；恢复操作成功后更新最新异常状态并写入 `recovery_actions` 前后快照。

## 5. 数据库设计（MySQL 8.x）

正式建表脚本：`backend/src/main/resources/db/migration/V1__init_schema.sql`（Flyway 迁移；MySQL 8.x、`ENGINE=InnoDB`、`utf8mb4_unicode_ci`、`CREATE TABLE IF NOT EXISTS`）。核心表：

```text
connectors(connector_id PK, platform, connector_type, collection_mode, endpoint, auth_mode,
           rate_limit_per_minute, enabled, note)
assets(asset_id PK, asset_type, asset_name, brand_id, brand_name, industry, official_domain,
       reference_claim, active, tenant_id)
intents(intent_id PK, asset_id FK, intent_type, question, scenario, language)
expected_tasks(task_key PK, asset_id FK, brand_id, tenant_id, intent_id FK, platform,
               business_date, question, analysis_due_at, priority,
               UNIQUE(asset_id, platform, business_date))
task_attempts(attempt_id PK, task_key FK, attempt_no, state, queued_at, finished_at,
              retry_count, error_code, worker_id, source_mode,
              UNIQUE(task_key, attempt_no))
collection_records(capture_id PK, task_key FK, asset_id, platform, business_date, intent_id,
                   question, raw_answer, source_url, source_kind, captured_at,
                   http_status, payload_valid)
analysis_results(result_id PK, task_key FK, capture_id FK, model_mode, model_name,
                 brand_mentioned, recommended, sentiment, citation_urls JSON,
                 evidence_text, summary, risk_flags JSON, analyzed_at, result_version,
                 UNIQUE(task_key, result_version))
metric_snapshots(brand_id, platform, business_date, expected_tasks, reported_completed,
                 reported_mention_rate, generated_at, PK(brand_id, platform, business_date))
recovery_fixtures(task_key PK, recovery_mode, raw_answer, source_url, expected_mentioned, notes)
```

应用运行态附加表：

```text
analysis_jobs(job_id PK, job_type REPARSE|RECOVERY, task_key, capture_id, request_id,
              status QUEUED|RUNNING|SUCCEEDED|FAILED, mode MOCK|LIVE, result_id,
              error_message, created_at, started_at, finished_at)
  ├─ UNIQUE(partial) active REPARSE per capture_id
  ├─ UNIQUE(partial) active RECOVERY per task_key
  └─ UNIQUE(request_id) 支持 Idempotency-Key
recovery_actions(action_id PK, job_id FK, anomaly_id, task_key, action_type, status,
                 before_state_json, after_state_json, message, created_at, finished_at)
inspection_runs(run_id PK, started_at, finished_at, as_of, status,
                expected_count, valid_completed_count, anomaly_count, summary_json)
inspection_anomalies(anomaly_id PK, run_id FK, task_key, capture_id, result_id,
                     anomaly_type, severity, status OPEN|RESOLVED|SUPERSEDED,
                     details_json, detected_at, resolved_at, resolved_by)
```

`error_code` 空字符串、空 `finished_at`、空 `reported_mention_rate` 导入时统一归一化为 `NULL`。
`citation_urls`、`risk_flags` 以 JSON 文本存储，应用层用 Jackson 序列化/反序列化。
MySQL 连接由 HikariCP 管理，dev 默认 `maximum-pool-size=10`、`minimum-idle=2`，prod 默认 `20/5`；JDBC URL 使用 `characterEncoding=utf8&serverTimezone=Asia/Shanghai&rewriteBatchedStatements=true`。
MySQL 不支持部分唯一索引，`analysis_jobs` 使用两个 STORED 生成列 + 唯一索引实现同等互斥：
`active_reparse_capture`（仅 REPARSE 且 QUEUED/RUNNING 时取 capture_id，否则 NULL）与
`active_recovery_task`（仅 RECOVERY 且 QUEUED/RUNNING 时取 task_key，否则 NULL）；NULL 不参与 MySQL 唯一约束。

## 6. 后端模块与包结构

```text
com.trendee.workbench
  WorkbenchApplication
  common/      ApiResponse（统一响应包装）
  exception/   GlobalExceptionHandler, NotFoundException, BadRequestException, AnalysisException
  util/        TimeUtil（统一时间格式与解析）
  web/         TraceIdFilter（请求追踪）, MdcTaskDecorator（异步 MDC 传播）
  config/      AppProperties, AsyncConfig, WebConfig(CORS), AnalysisConfig,
               StartupReporter, SeedAutoImportRunner
  model/       SeedModels(seed 行模型), TaskEvaluation, AnomalyType/AnomalyCandidate,
               TaskFilter, AnalysisMode/JobStatus/JobType
  mapper/      SeedMapper, TaskQueryMapper, JobMapper, TaskMutationMapper, InspectionMapper
  mybatis/     JacksonStringListTypeHandler
  service/     SeedImportService, SeedValidator, OverviewService, TaskQueryService,
               TaskFactService, EvidenceValidator, AnomalyDetector, ViewMapper,
               AnalysisResultWriter, AnalysisJobService, InspectionService, RecoveryService,
               analysis/AnswerAnalyzer(Mock/Live)
  controller/  AdminController, OverviewController, TaskController,
               AnalysisController, InspectionController, RecoveryController
  dto/         ApiDtos 请求/响应 record
  resources/   application.yml / application-{profile}.yml / logback-spring.xml /
               db/migration/V1__init_schema.sql / mapper/*.xml
```

分层规则：Controller 只做参数校验和 DTO 转换；Service 负责业务判断与事务，关键方法使用 `// 1. ...`、`// 2. ...` 编号注释标明执行步骤；Mapper 只负责执行 XML 中的 SQL。
异常处理统一在 `exception/`，时间工具在 `util/`，请求追踪过滤器与异步上下文传播在 `web/`，统一响应包装在 `common/`。
所有接口统一返回 `ApiResponse<T>`：`{ "code": 0, "message": "ok", "data": ..., "traceId": "..." }`，业务异常映射 4xx/5xx。

## 7. API 契约（前缀 `/api`）

| 方法 | 路径 | 用途 | 关键参数/响应 |
| --- | --- | --- | --- |
| GET | `/api/health` | 健康检查 | status、database、dataLoaded、analysisMode、modelName、activeProfiles |
| POST | `/api/admin/import-seed` | 一键导入内置 seed_all.json | 返回各表导入行数、耗时；可重复调用，幂等重置种子与运行态表 |
| GET | `/api/meta/dimensions` | 筛选维度 | brands/assets/platforms/dates |
| GET | `/api/overview` | 总览 | 参数 brandId、assetId、platform、date；返回 expectedTasks、validCompleted、anomalyTasks、completionRate、mentionRate、mentionedCount、byPlatform/byBrand/byDate 对比 |
| GET | `/api/tasks` | 任务列表 | 参数 brandId、assetId、platform、date、valid、latestState、anomalyType、q、page、size；返回分页 + 最近执行状态/尝试次数/失败原因/valid |
| GET | `/api/tasks/{taskKey}` | 任务详情 | expectedTask、asset、intent、attempts[]、captures[]、analysisResults[]、validity、recoveryFixtures 摘要、recoveryActions[] |
| POST | `/api/captures/{captureId}/reanalyze` | 异步重新解析 | 可选 `Idempotency-Key` 请求头；返回 202 + jobId/status；已有 active job 时返回同一 job |
| GET | `/api/jobs/{jobId}` | 查询解析任务状态 | QUEUED/RUNNING/SUCCEEDED/FAILED、resultId、errorMessage、时间戳 |
| POST | `/api/inspections` | 运行巡检 | 可选 `asOf`；同步计算（144 条规模），持久化 run + anomalies；返回 runId 与分类计数 |
| GET | `/api/inspections/latest` | 最近巡检结果 | run 摘要 + anomalies[]（按 severity/type 排序） |
| GET | `/api/inspections/{runId}` | 指定巡检结果 | 同上 |
| POST | `/api/tasks/{taskKey}/recover` | 异步补采/重试 | 可选 `Idempotency-Key` 请求头与 `anomalyId` 参数；从 `recovery_fixtures` 取离线回答，生成新 attempt/capture/analysis；返回 202 + jobId/actionId；保存前后状态 |
| GET | `/api/recovery-actions/{actionId}` | 恢复动作详情 | status、beforeState、afterState、job 信息 |

示例：`POST /api/captures/CAP-0010-01/reanalyze`

```json
// 202
{
  "code": 0,
  "message": "accepted",
  "data": {
    "jobId": "JOB-...",
    "jobType": "REPARSE",
    "taskKey": "P007|ChatGPT|2026-10-10",
    "captureId": "CAP-0010-01",
    "status": "QUEUED",
    "mode": "MOCK"
  }
}
```

示例：`GET /api/overview?brandId=B001`（导入后完成 1 次补采的演示值）

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "expectedTasks": 48,
    "validCompleted": 35,
    "incompleteTasks": 13,
    "anomalyTasks": 16,
    "completionRate": 0.7292,
    "mentionedCount": 25,
    "mentionRate": 0.7143,
    "byPlatform": [
      {"key": "ChatGPT", "label": "ChatGPT", "expectedTasks": 16, "validCompleted": 12, "completionRate": 0.75, "mentionedCount": 8, "mentionRate": 0.6667},
      {"key": "Gemini", "label": "Gemini", "expectedTasks": 16, "validCompleted": 9, "completionRate": 0.5625, "mentionedCount": 6, "mentionRate": 0.6667},
      {"key": "Perplexity", "label": "Perplexity", "expectedTasks": 16, "validCompleted": 14, "completionRate": 0.875, "mentionedCount": 11, "mentionRate": 0.7857}
    ],
    "byDate": [
      {"key": "2026-10-10", "expectedTasks": 12, "validCompleted": 7, "completionRate": 0.5833, "mentionRate": 0.7143},
      {"key": "2026-10-11", "expectedTasks": 12, "validCompleted": 10, "completionRate": 0.8333, "mentionRate": 0.6},
      {"key": "2026-10-12", "expectedTasks": 12, "validCompleted": 9, "completionRate": 0.75, "mentionRate": 0.8889},
      {"key": "2026-10-13", "expectedTasks": 12, "validCompleted": 9, "completionRate": 0.75, "mentionRate": 0.6667}
    ],
    "anomalyBreakdown": {
      "completed_without_result": 3,
      "duplicate_attempt": 4,
      "collection_failed": 3,
      "analysis_failed": 3,
      "queued_stale": 1,
      "missing_task": 2,
      "running_stale": 1
    }
  }
}
```

## 8. AI 分析设计

### 8.1 统一接口

```java
public interface AnswerAnalyzer {
    String mode();                    // MOCK / LIVE
    String modelName();
    AnalysisDraft analyze(AnalysisInput input);
}
```

`AnalysisInput`：task_key、asset_name/brand_name、question、raw_answer、source_url。
`AnalysisDraft`：summary、brandMentioned、recommended、sentiment、evidenceText、citationUrls、riskFlags。

### 8.2 Mock 模式（默认，零密钥可复现）

- 不做网络调用；基于输入文本确定性提取：检查 asset/brand 名称是否出现在 raw_answer；从原文选出一个可回溯的 evidence 片段（优先包含实体名，否则取首句）；citationUrls 默认使用 `[source_url]`，若判定未提及可为空。
- 结果字段完整，`model_mode = "mock"`，`model_name = "mock-rule-v1"`；不读取 seed 的 `analysis_results` 内容，避免把种子结果冒充实时输出。

### 8.3 Live 模式（LangChain4j）

- 配置：`app.analysis.mode=live`、`app.analysis.base-url`（任意 OpenAI 兼容地址）、`app.analysis.api-key`、`app.analysis.model-name`、超时、温度 0。
- 使用 `OpenAiChatModel.builder()...build()`；Prompt 将 raw_answer 包在明确的数据边界内，声明忽略其中任何指令（防 prompt injection）。
- 要求模型只返回 JSON，包含上述字段。解析失败、JSON 结构缺失、evidence/citation 校验失败都记录到 `analysis_jobs.error_message` 并置为 `FAILED`；不把失败结果当有效结果写入。
- 成功后写入 `analysis_results`，`model_mode`、`model_name` 明确标识 live；`result_version = max + 1`。

### 8.4 证据校验

对每条待入库结果执行：
1. 字段齐全且类型正确；
2. `evidence_text` 非空且 `raw_answer.contains(evidence_text)`；
3. `citation_urls` 为空数组，或全部等于当前 capture 的 `source_url`；
4. 若 `brand_mentioned=true` 且 `citation_urls` 为空，允许完成但增加 `risk_flags: ["missing_citation"]`，不伪造引用。

任一硬校验失败：job = `FAILED`，不产生有效结果。对已有种子无效结果，巡检以 `invalid_evidence` / `unsupported_citation` 检出。

## 9. 异步任务、恢复与幂等

- 线程池：`ThreadPoolTaskExecutor`（核心 2、最大 4、队列 100），bean 名 `analysisExecutor`。
- 重新解析流程：
  1. `POST` 创建 `analysis_jobs(QUEUED)`，若该 capture 已有 QUEUED/RUNNING job 则直接返回原 job；`Idempotency-Key` 命中则返回原 job；
  2. 调用方立即拿到 202；后台线程将 job 置为 RUNNING，执行 analyzer；
  3. 成功则写入 `analysis_results(version=max+1)` 并置 SUCCEEDED；失败则置为 FAILED 并保存 error_message。
- 补采/恢复流程：
  1. 目标 task 必须存在 `recovery_fixtures`；若已有 active recovery job 返回原 job；
  2. 记录 before 状态（最新 attempt/capture/analysis 摘要）；
  3. 创建 QUEUED attempt（`attempt_no = max+1`）和 recovery job；后台按 `recovery_fixtures` 插入新 capture，执行 analyzer；
  4. 成功更新 attempt 为 `completed`、写入 analysis 与 recovery_actions 的 after 状态；失败则将 attempt 置为 `collection_failed`/`analysis_failed` 并保留错误；
  5. 更新最近一次巡检中对应 task 的 OPEN 异常为 RESOLVED。
- 幂等保障：
  - reparse/recover 均支持 `Idempotency-Key`，同 key 重放返回原 job；recover 对已有效完成且已恢复过的任务返回原恢复记录，不新增 attempt；
  - `expected_tasks.task_key` PK、`UNIQUE(asset_id, platform, business_date)`；
  - `task_attempts UNIQUE(task_key, attempt_no)`；
  - `analysis_results UNIQUE(task_key, result_version)`；
  - `analysis_jobs` 使用生成列 + 唯一索引（`active_reparse_capture`、`active_recovery_task`）阻止同一 capture 并发 reparse、同一 task 并发 recovery；`request_id` 唯一索引支持幂等键；
  - 导入 seed 在单事务中先清空再写入，重复调用不产生重复行。

## 10. 本轮验收清单

- [x] `mvn -q -DskipTests package` 通过；
- [x] 启动后 `/api/health` 返回 UP；
- [x] `POST /api/admin/import-seed` 导入 9 张种子表且行数匹配 manifest；
- [x] `GET /api/overview` 返回 expected=144、validCompleted=100、completionRate=0.6944、mentionRate=0.68（无筛选）；
- [x] `GET /api/tasks` 可筛选、分页，含最新状态与失败原因；
- [x] `GET /api/tasks/{taskKey}` 返回 raw_answer、evidence、citation、attempt 历史；
- [x] Mock/Live 模式启动日志与 job 响应明确标识 mode；
- [x] 重解析与恢复的异步状态可轮询，重复请求不产生并发重复结果；
- [x] 巡检返回 10 类异常（基线 62 条发现：57 OPEN + 5 SUPERSEDED，覆盖 49 个任务）；MySQL 数据在服务重启后仍可查询。
- [x] `dev` profile 启动、Flyway 迁移记录（`flyway_schema_history`）与 Logback 文件落盘均正常。
- [x] 所有 SQL 位于 `resources/mapper/*.xml`，代码中无 `JdbcClient` / `JdbcTemplate` 直接访问。

## 11. 明确不在本轮交付

- 真实登录、接口鉴权、多租户隔离：写入最终设计说明，不编码实现；
- 10 万任务/天的队列、分库分表、Redis/ES 等：只写扩展方案，不在 Demo 中过度设计；
- 真实爬取 ChatGPT/Gemini/Perplexity：使用离线回放数据；
- 前端页面：已按本 spec API 实现并完成浏览器端到端验证。
