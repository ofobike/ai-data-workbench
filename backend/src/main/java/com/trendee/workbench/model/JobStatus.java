package com.trendee.workbench.model;

/** 异步 job 状态机：QUEUED → RUNNING → SUCCEEDED / FAILED；isActive 用于幂等互斥判断。 */
public enum JobStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED;

    public boolean isActive() {
        return this == QUEUED || this == RUNNING;
    }
}
