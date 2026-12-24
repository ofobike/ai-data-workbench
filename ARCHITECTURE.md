# 系统架构与扩展设计

本文控制在 2 页以内，对应笔试第 7 部分。当前已实现 Spring Boot + MySQL + MyBatis XML + Flyway + LangChain4j 后端以及 Vue 3 前端；已完成真实 Live 模型重新解析验证并录制 Demo 视频，自动化测试待补充。

## 1. 架构图

```mermaid
flowchart LR
    subgraph Client[客户端]
        Browser[浏览器] --> FE["Vue 3 + Vite 前端"]
    end

    FE -->|"REST / JSON<br/>X-Trace-Id"| API["Nginx / Vite 代理<br/>Spring Boot API 层"]
    API --> OF[Overview / TaskQuery Service]
    API --> JOB[AnalysisJob / Recovery Service]
    API --> INS[Inspection Service]
    API --> REC[Recovery Service]

    OF --> FACT[TaskFactService<br/>事实聚合与四状态]
    INS --> FACT
    INS --> DET[AnomalyDetector]
    FACT --> MAP[MyBatis Mapper XML]
    DET --> MAP

    JOB --> POOL["ThreadPoolTaskExecutor<br/>MdcTaskDecorator"]
    REC --> POOL
    POOL --> ANA[AnswerAnalyzer]
    ANA -->|Mock| MOCK[MockAnswerAnalyzer<br/>规则解析]
    ANA -->|Live| LLM["LangChain4j<br/>OpenAI 兼容模型"]
    ANA --> VAL[EvidenceValidator<br/>原文子串 / 来源校验]
    VAL --> MAP

    MAP --> DB[(MySQL 8.4<br/>业务表 + job/巡检表)]
    MIG[Flyway 迁移<br/>V1__init_schema.sql] --> DB

    API -. 日志 / MDC .-> LOG[Logback + traceId]
    POOL -. 继承 traceId .-> LOG
```

实现说明：当前为单 Spring Boot 进程，API 与异步 worker 同进程；异步状态和恢复前后快照落库在 `analysis_jobs`、`recovery_actions`、`inspection_*`；`task_key` 和数据库唯一约束兜底幂等。

## 2. 10 万/天任务如何扩展

- **Connector / Collector**：Connector 只负责平台认证与拉取，Collector 生成任务消息并写入队列（RabbitMQ、Redis Stream 或 Kafka 任选其一），API 不执行同步采集。
- **队列 / Runner**：Runner 水平扩展，按租约批量领取 task，至少一次投递 + 幂等落库；任务超时由巡检回收，不能只依赖本地线程池。
- **数据库**：优先 MySQL 单主 + 读副本；按 `business_date` 做分区/归档；为 `(platform, business_date)`、`(task_key, state)`、`(analysis_due_at)` 建索引；批量写入、批处理分析；总览改 SQL 聚合/分页，避免每次请求整表加载。
- **前端查询**：服务端分页、筛选、聚合；异步 job 用轮询或 SSE，不拉全量任务到浏览器。
- **避免过度设计**：当前 144 任务不提前分库分表、微服务或上 K8s；先把队列、幂等、索引、批处理、监控做对，指标证明瓶颈后再拆分。

## 3. 认证、授权、多租户与 API 版本

- **认证**：OIDC/SSO 或 JWT；网关校验签名后把 `tenant_id`、`user_id`、`roles` 放入服务端上下文，不信任前端传入的 tenant。
- **授权**：RBAC/ABAC，接口级权限 + 数据级过滤；所有 Mapper SQL 强制 `tenant_id = #{tenantId}`；管理操作写审计日志。
- **多租户**：业务表保留 `tenant_id`，唯一键包含租户维度，例如 `(tenant_id, task_key)`；大租户后续再按 tenant 分库。
- **API 版本**：统一前缀 `/api/v1`；破坏性变更升 v2，兼容期保留旧版本并维护 OpenAPI 文档。

示例：

```http
GET /api/v1/tasks?platform=ChatGPT&businessDate=2026-10-10&page=1&size=20
Authorization: Bearer <token>
X-Trace-Id: trace-123
```

```json
{
  "code": 0,
  "data": {
    "items": [
      { "taskKey": "B001|ChatGPT|2026-10-10", "validCompleted": true }
    ],
    "page": 1,
    "size": 20,
    "total": 144
  },
  "traceId": "trace-123"
}
```

## 4. T+2 完整性、统计错误、补偿与幂等

业务键固定为 `task_key = asset_id|platform|business_date`，`expected_tasks.task_key` 为主键；`analysis_due_at` 表示 T+2 交付时限。每日 T+2 12:00 前运行巡检，对照应有任务与有效结果；按 attempt 状态区分缺失、采集失败、分析失败、超时/卡住、重复执行和证据不一致；再重算 `metric_snapshots` 与事实明细对比，发现统计错误。

完整性候选 SQL（示意，证据子串和引用校验由 Java `EvidenceValidator` 完成）：

```sql
WITH latest_attempt AS (
  SELECT task_key, state,
         ROW_NUMBER() OVER (PARTITION BY task_key ORDER BY attempt_no DESC) AS rn
  FROM task_attempts
),
latest_capture AS (
  SELECT task_key, capture_id, payload_valid,
         ROW_NUMBER() OVER (PARTITION BY task_key ORDER BY captured_at DESC, capture_id DESC) AS rn
  FROM collection_records
),
latest_result AS (
  SELECT task_key, capture_id,
         ROW_NUMBER() OVER (PARTITION BY task_key ORDER BY result_version DESC) AS rn
  FROM analysis_results
)
SELECT e.task_key
FROM expected_tasks e
LEFT JOIN latest_attempt a ON a.task_key = e.task_key AND a.rn = 1
LEFT JOIN latest_capture c ON c.task_key = e.task_key AND c.rn = 1
LEFT JOIN latest_result r ON r.task_key = e.task_key AND r.rn = 1
WHERE e.analysis_due_at <= :as_of
  AND NOT (a.state = 'completed' AND c.payload_valid = 1 AND r.capture_id = c.capture_id);
```

补偿与幂等：

- 候选缺失任务进入 recovery 作业：从 `recovery_fixtures` 或真实补采生成新 attempt、capture 和新 `result_version`，保存 before/after 状态；成功并通过证据校验后才把最近巡检异常标为 `RESOLVED`。
- 已有 `analysis_jobs.request_id` 唯一索引（`Idempotency-Key`）；在用生成列唯一索引限制同一 capture/task 的活跃 job；`task_attempts UNIQUE(task_key, attempt_no)`、`analysis_results UNIQUE(task_key, result_version)` 防止重复业务结果。
- 插入冲突时重查原 job/action 并返回原结果；重试使用同一幂等键，不新增重复 attempt/result。
- 当前实现的 `synchronized` 锁只在单 JVM 内有效；多实例部署时改用队列消费者幂等、数据库租约/乐观锁或 Redis 分布式锁。

## 5. AI 工具参与与人工检查

- AI 工具：用于需求拆解、spec/接口字段草稿、后端分包与骨架、MyBatis XML、前端页面初稿、注释和文档初稿；不参与真实密钥或客户数据处理。
- 人工（本人检查、测试和修改）：复核状态口径、有效完成判定、证据/引用校验和幂等规则；实际执行 Maven 构建、启动 MySQL/Flyway、导入 seed、总览/任务/重解析/巡检/补采恢复与 traceId 验证；根据测试结果调整规则、修复接口和页面交互；完成密钥扫描、打包和 GitHub 提交检查。
- 自动化测试尚未补齐，当前验证以人工命令和浏览器实测为主；后续需要补充单元/集成测试固化上述检查。
- 题目未要求量化 AI/人工代码占比，本项目不虚报百分比。
