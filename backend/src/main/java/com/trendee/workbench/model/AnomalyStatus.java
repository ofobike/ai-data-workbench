package com.trendee.workbench.model;

/** 异常状态：OPEN 未处理；RESOLVED 已恢复；SUPERSEDED 已被更新版本结果取代（仅保留审计）。 */
public enum AnomalyStatus {
    OPEN,
    RESOLVED,
    SUPERSEDED
}
