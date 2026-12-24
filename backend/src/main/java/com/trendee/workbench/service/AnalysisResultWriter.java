package com.trendee.workbench.service;

import com.trendee.workbench.exception.AnalysisException;
import com.trendee.workbench.util.TimeUtil;
import com.trendee.workbench.model.AnalysisDraft;
import com.trendee.workbench.model.AnalysisInput;
import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.ValidationResult;
import com.trendee.workbench.mapper.TaskMutationMapper;
import com.trendee.workbench.service.analysis.AnswerAnalyzer;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;

// 分析结果落库：调分析器 -> 校验 -> 分配下一个版本号 -> insert。
// versionLock 只保护单 JVM，跨实例靠 uk_result_task_version 唯一键兜底。
@Component
public class AnalysisResultWriter {

    private final AnswerAnalyzer analyzer;
    private final EvidenceValidator evidenceValidator;
    private final TaskMutationMapper taskMutationMapper;
    private final Object versionLock = new Object();

    public AnalysisResultWriter(AnswerAnalyzer analyzer, EvidenceValidator evidenceValidator,
            TaskMutationMapper taskMutationMapper) {
        this.analyzer = analyzer;
        this.evidenceValidator = evidenceValidator;
        this.taskMutationMapper = taskMutationMapper;
    }

    // 校验失败抛 AnalysisException，由 job/recovery 记失败。
    public String analyzeAndPersist(AnalysisInput input, CollectionRecordRow capture) {
        // 1. 调 Mock/Live 分析器
        AnalysisDraft draft = analyzer.analyze(input);
        // 2. 校验草稿
        ValidationResult validation = evidenceValidator.validateDraft(draft, capture.rawAnswer(), capture.sourceUrl());
        if (!validation.validResult()) {
            throw new AnalysisException("分析结果校验失败：" + String.join(",", validation.issues()));
        }
        // 3. 取版本号后立刻插入，中间不能放别的写入
        synchronized (versionLock) {
            int version = taskMutationMapper.nextResultVersion(input.taskKey());
            String resultId = newResultId();
            AnalysisResultRow row = new AnalysisResultRow(
                    resultId,
                    input.taskKey(),
                    capture.captureId(),
                    analyzer.mode().name().toLowerCase(Locale.ROOT),
                    analyzer.modelName(),
                    draft.brandMentioned(),
                    draft.recommended(),
                    draft.sentiment(),
                    draft.citationUrls(),
                    draft.evidenceText(),
                    draft.summary(),
                    draft.riskFlags(),
                    TimeUtil.now(),
                    version);
            taskMutationMapper.insertAnalysisResult(row);
            return resultId;
        }
    }

    public AnswerAnalyzer analyzer() {
        return analyzer;
    }

    private static String newResultId() {
        return "ANA-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT);
    }
}
