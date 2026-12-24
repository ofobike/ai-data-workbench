package com.trendee.workbench.model;

import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import java.util.List;

/**
 * 单个业务任务的聚合评估结果。
 * latestAttempt/latestCapture/latestAnalysis 分别按 attempt_no、captured_at、result_version 取最新；
 * validCompleted 是“有效完成”的唯一判定入口，不同字段之间的口径不要在其他类中重复实现。
 */
public record TaskEvaluation(
        ExpectedTaskRow task,
        List<TaskAttemptRow> attempts,
        List<CollectionRecordRow> captures,
        List<AnalysisResultRow> analyses,
        TaskAttemptRow latestAttempt,
        CollectionRecordRow latestCapture,
        AnalysisResultRow latestAnalysis,
        ValidationResult latestValidation,
        boolean executed,
        boolean collected,
        boolean analyzed,
        boolean validCompleted,
        boolean mentioned) {

    public int attemptCount() {
        return attempts.size();
    }
}
