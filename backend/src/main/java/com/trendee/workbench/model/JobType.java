package com.trendee.workbench.model;

/** 异步任务类型：REPARSE 对已有回答重新解析，RECOVERY 执行离线补采 + 解析。 */
public enum JobType {
    REPARSE,
    RECOVERY
}
