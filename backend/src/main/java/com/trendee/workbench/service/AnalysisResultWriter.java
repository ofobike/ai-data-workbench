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

/**
 * 分析结果落库器：统一执行“调用分析器 → 校验草稿 → 分配下一个 result_version → 插入结果”。
 * versionLock 防止同一 JVM 内两个异步任务同时为同一 task 分配相同版本号；
 * 数据库唯一键 uk_result_task_version 作为最终幂等防线。
 */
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

    /**
     * 执行分析并写入新版本结果。校验失败会抛出 AnalysisException，由调用方把 job/attempt 标记为失败。
     */
    public String analyzeAndPersist(AnalysisInput input, CollectionRecordRow capture) {
        // 1. 调用 Mock/Live 分析器生成结构化草稿
        AnalysisDraft draft = analyzer.analyze(input);
        // 2. 校验证据可追溯性与引用来源，失败抛异常由 job 落库 FAILED
        ValidationResult validation = evidenceValidator.validateDraft(draft, capture.rawAnswer(), capture.sourceUrl());
        if (!validation.validResult()) {
            throw new AnalysisException("分析结果校验失败：" + String.join(",", validation.issues()));
        }
        // 3. 取 max(result_version)+1 与插入必须原子化，避免并发写出重复业务结果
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
