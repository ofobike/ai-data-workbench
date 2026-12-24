package com.trendee.workbench.service;

import com.trendee.workbench.exception.NotFoundException;
import com.trendee.workbench.util.TimeUtil;
import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.IntentRow;
import com.trendee.workbench.model.SeedModels.MetricSnapshotRow;
import com.trendee.workbench.model.SeedModels.RecoveryFixtureRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import com.trendee.workbench.model.TaskEvaluation;
import com.trendee.workbench.model.ValidationResult;
import com.trendee.workbench.mapper.TaskQueryMapper;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * 任务事实聚合服务：一次加载全部种子事实，按 task_key 分组并计算每个任务的最新记录与四状态。
 * 排序规则集中在这里（attempt_no、captured_at、result_version），其他服务不重复实现。
 */
@Service
public class TaskFactService {

    private static final Comparator<TaskAttemptRow> ATTEMPT_ORDER = Comparator
            .comparing(TaskAttemptRow::attemptNo, Comparator.nullsFirst(Integer::compareTo))
            .thenComparing(TaskAttemptRow::queuedAt, Comparator.nullsFirst(String::compareTo))
            .thenComparing(TaskAttemptRow::attemptId, Comparator.nullsFirst(String::compareTo));

    private static final Comparator<CollectionRecordRow> CAPTURE_ORDER = Comparator
            .comparing(CollectionRecordRow::capturedAt, Comparator.nullsFirst(String::compareTo))
            .thenComparing(CollectionRecordRow::captureId, Comparator.nullsFirst(String::compareTo));

    private static final Comparator<AnalysisResultRow> ANALYSIS_ORDER = Comparator
            .comparing(AnalysisResultRow::resultVersion, Comparator.nullsFirst(Integer::compareTo))
            .thenComparing(AnalysisResultRow::analyzedAt, Comparator.nullsFirst(String::compareTo))
            .thenComparing(AnalysisResultRow::resultId, Comparator.nullsFirst(String::compareTo));

    private final TaskQueryMapper taskQueryMapper;
    private final EvidenceValidator evidenceValidator;

    public TaskFactService(TaskQueryMapper taskQueryMapper, EvidenceValidator evidenceValidator) {
        this.taskQueryMapper = taskQueryMapper;
        this.evidenceValidator = evidenceValidator;
    }

    public TaskFactIndex loadIndex() {
        // 1. 通过 MyBatis Mapper 读取 8 类事实数据
        List<ExpectedTaskRow> tasks = taskQueryMapper.findAllExpectedTasks();
        List<TaskAttemptRow> attempts = taskQueryMapper.findAllAttempts();
        List<CollectionRecordRow> captures = taskQueryMapper.findAllCaptures();
        List<AnalysisResultRow> analyses = taskQueryMapper.findAllAnalyses();
        List<AssetRow> assets = taskQueryMapper.findAllAssets();
        List<IntentRow> intents = taskQueryMapper.findAllIntents();
        List<MetricSnapshotRow> snapshots = taskQueryMapper.findAllMetricSnapshots();
        List<RecoveryFixtureRow> recoveries = taskQueryMapper.findAllRecoveryFixtures();

        // 2. 按 task_key / capture_id / asset_id / intent_id 建立内存索引，供后续聚合复用
        return new TaskFactIndex(
                tasks,
                tasks.stream().collect(Collectors.toMap(ExpectedTaskRow::taskKey, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new)),
                group(attempts, TaskAttemptRow::taskKey),
                group(captures, CollectionRecordRow::taskKey),
                group(analyses, AnalysisResultRow::taskKey),
                captures.stream().collect(Collectors.toMap(CollectionRecordRow::captureId, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new)),
                assets.stream().collect(Collectors.toMap(AssetRow::assetId, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new)),
                intents.stream().collect(Collectors.toMap(IntentRow::intentId, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new)),
                snapshots,
                recoveries.stream().collect(Collectors.toMap(RecoveryFixtureRow::taskKey, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new)));
    }

    public List<TaskEvaluation> evaluateAll(TaskFactIndex index) {
        return index.tasks().stream().map(task -> evaluate(task, index)).toList();
    }

    public Optional<TaskEvaluation> evaluateByKey(String taskKey, TaskFactIndex index) {
        ExpectedTaskRow task = index.expectedByKey().get(taskKey);
        if (task == null) {
            return Optional.empty();
        }
        return Optional.of(evaluate(task, index));
    }

    public TaskEvaluation requireEvaluation(String taskKey, TaskFactIndex index) {
        return evaluateByKey(taskKey, index)
                .orElseThrow(() -> new NotFoundException("任务不存在：" + taskKey));
    }

    /**
     * 计算单个任务的有效完成：
     * 最新 attempt 必须 completed，最新 capture 合法，最新 analysis 通过证据/引用校验。
     * captured（已采集）和 analyzed（已分析）仅用于口径展示，不等于有效完成。
     */
    public TaskEvaluation evaluate(ExpectedTaskRow task, TaskFactIndex index) {
        // 1. 取出该任务的全部 attempt/capture/analysis，并复制为不可变列表
        String taskKey = task.taskKey();
        List<TaskAttemptRow> attempts = List.copyOf(index.attemptsByTask().getOrDefault(taskKey, List.of()));
        List<CollectionRecordRow> captures = List.copyOf(index.capturesByTask().getOrDefault(taskKey, List.of()));
        List<AnalysisResultRow> analyses = List.copyOf(index.analysesByTask().getOrDefault(taskKey, List.of()));

        // 2. 按统一排序规则选出最新 attempt、capture、analysis
        TaskAttemptRow latestAttempt = attempts.stream().max(ATTEMPT_ORDER).orElse(null);
        CollectionRecordRow latestCapture = captures.stream().max(CAPTURE_ORDER).orElse(null);
        AnalysisResultRow latestAnalysis = analyses.stream().max(ANALYSIS_ORDER).orElse(null);

        // 3. 校验最新结果并计算“已执行/已采集/已分析/有效完成”四状态
        ValidationResult validation = evidenceValidator.validate(latestAnalysis, latestCapture);
        boolean executed = !attempts.isEmpty();
        boolean collected = latestCapture != null && Boolean.TRUE.equals(latestCapture.payloadValid());
        boolean analyzed = latestCapture != null && latestAnalysis != null;
        boolean validCompleted = latestAttempt != null
                && "completed".equalsIgnoreCase(latestAttempt.state())
                && validation.validResult();
        // 4. 仅有效完成才计入提及率分子与分母
        boolean mentioned = validCompleted && latestAnalysis != null && Boolean.TRUE.equals(latestAnalysis.brandMentioned());

        return new TaskEvaluation(task, attempts, captures, analyses, latestAttempt, latestCapture, latestAnalysis,
                validation, executed, collected, analyzed, validCompleted, mentioned);
    }

    /** 生成恢复动作前后状态快照，包含四状态、计数、latest 记录摘要与校验问题。 */
    public Map<String, Object> snapshot(TaskEvaluation evaluation) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskKey", evaluation.task().taskKey());
        snapshot.put("executed", evaluation.executed());
        snapshot.put("collected", evaluation.collected());
        snapshot.put("analyzed", evaluation.analyzed());
        snapshot.put("validCompleted", evaluation.validCompleted());
        snapshot.put("mentioned", evaluation.mentioned());
        snapshot.put("attemptCount", evaluation.attemptCount());
        snapshot.put("captureCount", evaluation.captures().size());
        snapshot.put("analysisCount", evaluation.analyses().size());
        snapshot.put("validationIssues", evaluation.latestValidation().issues());
        snapshot.put("latestAttempt", evaluation.latestAttempt() == null ? null : attemptMap(evaluation.latestAttempt()));
        snapshot.put("latestCapture", evaluation.latestCapture() == null ? null : captureMap(evaluation.latestCapture()));
        snapshot.put("latestAnalysis", evaluation.latestAnalysis() == null ? null : analysisMap(evaluation));
        return snapshot;
    }

    private Map<String, Object> attemptMap(TaskAttemptRow attempt) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("attemptId", attempt.attemptId());
        map.put("attemptNo", attempt.attemptNo());
        map.put("state", attempt.state());
        map.put("queuedAt", attempt.queuedAt());
        map.put("finishedAt", attempt.finishedAt());
        map.put("retryCount", attempt.retryCount());
        map.put("errorCode", attempt.errorCode());
        return map;
    }

    private Map<String, Object> captureMap(CollectionRecordRow capture) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("captureId", capture.captureId());
        map.put("sourceUrl", capture.sourceUrl());
        map.put("sourceKind", capture.sourceKind());
        map.put("capturedAt", capture.capturedAt());
        map.put("httpStatus", capture.httpStatus());
        map.put("payloadValid", capture.payloadValid());
        return map;
    }

    private Map<String, Object> analysisMap(TaskEvaluation evaluation) {
        AnalysisResultRow analysis = evaluation.latestAnalysis();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("resultId", analysis.resultId());
        map.put("captureId", analysis.captureId());
        map.put("resultVersion", analysis.resultVersion());
        map.put("modelMode", analysis.modelMode());
        map.put("modelName", analysis.modelName());
        map.put("brandMentioned", analysis.brandMentioned());
        map.put("recommended", analysis.recommended());
        map.put("evidenceValid", evaluation.latestValidation().evidenceValid());
        map.put("citationValid", evaluation.latestValidation().citationValid());
        map.put("validResult", evaluation.latestValidation().validResult());
        map.put("issues", evaluation.latestValidation().issues());
        return map;
    }

    public String now() {
        return TimeUtil.now();
    }

    private static <T> Map<String, List<T>> group(List<T> rows, Function<T, String> keyFn) {
        return rows.stream().collect(Collectors.groupingBy(keyFn, LinkedHashMap::new, Collectors.toList()));
    }

    public record TaskFactIndex(
            List<ExpectedTaskRow> tasks,
            Map<String, ExpectedTaskRow> expectedByKey,
            Map<String, List<TaskAttemptRow>> attemptsByTask,
            Map<String, List<CollectionRecordRow>> capturesByTask,
            Map<String, List<AnalysisResultRow>> analysesByTask,
            Map<String, CollectionRecordRow> capturesById,
            Map<String, AssetRow> assetsById,
            Map<String, IntentRow> intentsById,
            List<MetricSnapshotRow> snapshots,
            Map<String, RecoveryFixtureRow> recoveryByTask) {
    }
}
