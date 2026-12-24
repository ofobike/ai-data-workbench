package com.trendee.workbench.model;

import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import java.util.List;

// 单个任务的聚合结果。最新记录按 attempt_no / captured_at / result_version 取，
// 有效完成统一由 TaskFactService.evaluate 算好，其他地方直接复用。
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
