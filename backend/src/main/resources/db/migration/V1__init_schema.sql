-- Flyway V1：AI 数据采集与分析工作台 MySQL 8.x 初始化脚本
-- 使用 IF NOT EXISTS 兼容已由旧 schema 初始化过的库；后续结构变更请新增 V2__xxx.sql，不要修改已执行过的迁移。
-- 数据库需提前创建：CREATE DATABASE langchain4j CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- 采集源配置（离线回放来源）
CREATE TABLE IF NOT EXISTS connectors (
    connector_id VARCHAR(64) NOT NULL,
    platform VARCHAR(64) NOT NULL,
    connector_type VARCHAR(64),
    collection_mode VARCHAR(64),
    endpoint VARCHAR(255),
    auth_mode VARCHAR(64),
    rate_limit_per_minute INT,
    enabled TINYINT(1) NOT NULL DEFAULT 1,
    note TEXT,
    PRIMARY KEY (connector_id),
    KEY idx_connectors_platform (platform)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 监测资产（品牌 brand + 产品 product）
CREATE TABLE IF NOT EXISTS assets (
    asset_id VARCHAR(64) NOT NULL,
    asset_type VARCHAR(32) NOT NULL,
    asset_name VARCHAR(255) NOT NULL,
    brand_id VARCHAR(64) NOT NULL,
    brand_name VARCHAR(255),
    industry VARCHAR(128),
    official_domain VARCHAR(255),
    reference_claim TEXT,
    active TINYINT(1) NOT NULL DEFAULT 1,
    tenant_id VARCHAR(64) NOT NULL,
    PRIMARY KEY (asset_id),
    KEY idx_assets_brand (brand_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 用户意图（与资产关联）
CREATE TABLE IF NOT EXISTS intents (
    intent_id VARCHAR(64) NOT NULL,
    asset_id VARCHAR(64) NOT NULL,
    intent_type VARCHAR(64),
    question VARCHAR(512) NOT NULL,
    scenario VARCHAR(255),
    language VARCHAR(32),
    PRIMARY KEY (intent_id),
    KEY idx_intents_asset (asset_id),
    CONSTRAINT fk_intents_asset FOREIGN KEY (asset_id) REFERENCES assets (asset_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 应有任务：业务唯一键 task_key = asset_id|platform|business_date
CREATE TABLE IF NOT EXISTS expected_tasks (
    task_key VARCHAR(128) NOT NULL,
    asset_id VARCHAR(64) NOT NULL,
    brand_id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) NOT NULL,
    intent_id VARCHAR(64) NOT NULL,
    platform VARCHAR(64) NOT NULL,
    business_date VARCHAR(16) NOT NULL,
    question VARCHAR(512) NOT NULL,
    analysis_due_at VARCHAR(32) NOT NULL,
    priority VARCHAR(32),
    PRIMARY KEY (task_key),
    UNIQUE KEY uk_expected_business (asset_id, platform, business_date),
    KEY idx_expected_filter (brand_id, platform, business_date, asset_id),
    CONSTRAINT fk_expected_asset FOREIGN KEY (asset_id) REFERENCES assets (asset_id),
    CONSTRAINT fk_expected_intent FOREIGN KEY (intent_id) REFERENCES intents (intent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 任务执行尝试：attempt_no 是同一业务任务的第几次尝试，不是业务主键
CREATE TABLE IF NOT EXISTS task_attempts (
    attempt_id VARCHAR(64) NOT NULL,
    task_key VARCHAR(128) NOT NULL,
    attempt_no INT NOT NULL,
    state VARCHAR(32) NOT NULL,
    queued_at VARCHAR(32),
    finished_at VARCHAR(32),
    retry_count INT NOT NULL DEFAULT 0,
    error_code VARCHAR(64),
    worker_id VARCHAR(64),
    source_mode VARCHAR(64),
    PRIMARY KEY (attempt_id),
    UNIQUE KEY uk_attempt_task_no (task_key, attempt_no),
    KEY idx_attempts_task (task_key, attempt_no),
    CONSTRAINT fk_attempt_task FOREIGN KEY (task_key) REFERENCES expected_tasks (task_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 原始回答采集记录；同一 task_key 允许重复采集，有效结果按最新记录判定
CREATE TABLE IF NOT EXISTS collection_records (
    capture_id VARCHAR(64) NOT NULL,
    task_key VARCHAR(128) NOT NULL,
    asset_id VARCHAR(64),
    platform VARCHAR(64),
    business_date VARCHAR(16),
    intent_id VARCHAR(64),
    question VARCHAR(512),
    raw_answer MEDIUMTEXT NOT NULL,
    source_url VARCHAR(512),
    source_kind VARCHAR(64),
    captured_at VARCHAR(32),
    http_status INT,
    payload_valid TINYINT(1) NOT NULL DEFAULT 1,
    PRIMARY KEY (capture_id),
    KEY idx_captures_task (task_key, captured_at),
    CONSTRAINT fk_capture_task FOREIGN KEY (task_key) REFERENCES expected_tasks (task_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- AI 结构化分析结果；result_version 递增，最新版本才是当前有效结果
CREATE TABLE IF NOT EXISTS analysis_results (
    result_id VARCHAR(64) NOT NULL,
    task_key VARCHAR(128) NOT NULL,
    capture_id VARCHAR(64) NOT NULL,
    model_mode VARCHAR(32) NOT NULL,
    model_name VARCHAR(128),
    brand_mentioned TINYINT(1) NOT NULL,
    recommended TINYINT(1) NOT NULL,
    sentiment VARCHAR(32),
    citation_urls TEXT NOT NULL,
    evidence_text TEXT,
    summary TEXT,
    risk_flags TEXT NOT NULL,
    analyzed_at VARCHAR(32) NOT NULL,
    result_version INT NOT NULL,
    PRIMARY KEY (result_id),
    UNIQUE KEY uk_result_task_version (task_key, result_version),
    KEY idx_analysis_task (task_key, result_version),
    KEY idx_analysis_capture (capture_id),
    CONSTRAINT fk_result_task FOREIGN KEY (task_key) REFERENCES expected_tasks (task_key),
    CONSTRAINT fk_result_capture FOREIGN KEY (capture_id) REFERENCES collection_records (capture_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 预置聚合报表快照；巡检会与明细重算结果做一致性核对
CREATE TABLE IF NOT EXISTS metric_snapshots (
    brand_id VARCHAR(64) NOT NULL,
    platform VARCHAR(64) NOT NULL,
    business_date VARCHAR(16) NOT NULL,
    expected_tasks INT,
    reported_completed INT,
    reported_mention_rate DOUBLE,
    generated_at VARCHAR(32),
    PRIMARY KEY (brand_id, platform, business_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 离线补采/重试输入，每个异常任务对应一条模拟回答
CREATE TABLE IF NOT EXISTS recovery_fixtures (
    task_key VARCHAR(128) NOT NULL,
    recovery_mode VARCHAR(64),
    raw_answer MEDIUMTEXT NOT NULL,
    source_url VARCHAR(512),
    expected_mentioned TINYINT(1),
    notes TEXT,
    PRIMARY KEY (task_key),
    CONSTRAINT fk_recovery_task FOREIGN KEY (task_key) REFERENCES expected_tasks (task_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 异步任务（重新解析 / 补采恢复）状态表
-- MySQL 不支持部分唯一索引，这里使用生成列 + 唯一索引实现同等互斥：
-- MySQL 中 NULL 不参与唯一性约束，因此只有 QUEUED/RUNNING 的活跃任务互斥，历史任务不受限制。
CREATE TABLE IF NOT EXISTS analysis_jobs (
    job_id VARCHAR(64) NOT NULL,
    job_type VARCHAR(32) NOT NULL,
    task_key VARCHAR(128) NOT NULL,
    capture_id VARCHAR(64),
    request_id VARCHAR(128),
    status VARCHAR(32) NOT NULL,
    mode VARCHAR(16) NOT NULL,
    result_id VARCHAR(64),
    error_message VARCHAR(1024),
    created_at VARCHAR(32) NOT NULL,
    started_at VARCHAR(32),
    finished_at VARCHAR(32),
    active_reparse_capture VARCHAR(64) GENERATED ALWAYS AS (
        CASE WHEN job_type = 'REPARSE' AND status IN ('QUEUED', 'RUNNING') THEN capture_id ELSE NULL END
    ) STORED,
    active_recovery_task VARCHAR(128) GENERATED ALWAYS AS (
        CASE WHEN job_type = 'RECOVERY' AND status IN ('QUEUED', 'RUNNING') THEN task_key ELSE NULL END
    ) STORED,
    PRIMARY KEY (job_id),
    UNIQUE KEY uk_job_request (request_id),
    UNIQUE KEY uk_active_reparse_capture (active_reparse_capture),
    UNIQUE KEY uk_active_recovery_task (active_recovery_task),
    KEY idx_jobs_task (task_key, created_at),
    KEY idx_jobs_status (status),
    CONSTRAINT fk_job_task FOREIGN KEY (task_key) REFERENCES expected_tasks (task_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 恢复动作留痕：保存操作前后任务快照，用于演示与审计
CREATE TABLE IF NOT EXISTS recovery_actions (
    action_id VARCHAR(64) NOT NULL,
    job_id VARCHAR(64) NOT NULL,
    anomaly_id VARCHAR(64),
    task_key VARCHAR(128) NOT NULL,
    action_type VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    before_state_json TEXT NOT NULL,
    after_state_json TEXT NOT NULL,
    message VARCHAR(1024),
    created_at VARCHAR(32) NOT NULL,
    finished_at VARCHAR(32),
    PRIMARY KEY (action_id),
    KEY idx_actions_task (task_key, created_at),
    KEY idx_actions_job (job_id),
    CONSTRAINT fk_action_job FOREIGN KEY (job_id) REFERENCES analysis_jobs (job_id),
    CONSTRAINT fk_action_task FOREIGN KEY (task_key) REFERENCES expected_tasks (task_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 巡检批次
CREATE TABLE IF NOT EXISTS inspection_runs (
    run_id VARCHAR(64) NOT NULL,
    started_at VARCHAR(32) NOT NULL,
    finished_at VARCHAR(32),
    as_of VARCHAR(32),
    status VARCHAR(32) NOT NULL,
    expected_count INT NOT NULL DEFAULT 0,
    valid_completed_count INT NOT NULL DEFAULT 0,
    anomaly_count INT NOT NULL DEFAULT 0,
    summary_json TEXT NOT NULL,
    PRIMARY KEY (run_id),
    KEY idx_runs_started (started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 巡检异常明细；task_key 为 NULL 表示聚合快照级异常（如 aggregate_inconsistency）
CREATE TABLE IF NOT EXISTS inspection_anomalies (
    anomaly_id VARCHAR(64) NOT NULL,
    run_id VARCHAR(64) NOT NULL,
    task_key VARCHAR(128),
    capture_id VARCHAR(64),
    result_id VARCHAR(64),
    anomaly_type VARCHAR(64) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    details_json TEXT NOT NULL,
    detected_at VARCHAR(32) NOT NULL,
    resolved_at VARCHAR(32),
    resolved_by VARCHAR(64),
    PRIMARY KEY (anomaly_id),
    KEY idx_inspection_anomalies_run (run_id, severity, anomaly_type),
    KEY idx_inspection_anomalies_task (task_key, status),
    CONSTRAINT fk_anomaly_run FOREIGN KEY (run_id) REFERENCES inspection_runs (run_id),
    CONSTRAINT fk_anomaly_task FOREIGN KEY (task_key) REFERENCES expected_tasks (task_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
