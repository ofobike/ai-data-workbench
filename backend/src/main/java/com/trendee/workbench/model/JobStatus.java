package com.trendee.workbench.model;

// QUEUED/RUNNING 是活跃状态，幂等互斥只针对这两种状态。
public enum JobStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED;

    public boolean isActive() {
        return this == QUEUED || this == RUNNING;
    }
}
