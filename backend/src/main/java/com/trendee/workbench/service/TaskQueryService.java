package com.trendee.workbench.service;

import com.trendee.workbench.dto.ApiDtos.AnalysisResultView;
import com.trendee.workbench.dto.ApiDtos.AssetView;
import com.trendee.workbench.dto.ApiDtos.CollectionRecordView;
import com.trendee.workbench.dto.ApiDtos.ExpectedTaskView;
import com.trendee.workbench.dto.ApiDtos.IntentView;
import com.trendee.workbench.dto.ApiDtos.PageResult;
import com.trendee.workbench.dto.ApiDtos.RecoveryFixtureView;
import com.trendee.workbench.dto.ApiDtos.TaskAttemptView;
import com.trendee.workbench.dto.ApiDtos.TaskDetailView;
import com.trendee.workbench.dto.ApiDtos.TaskSummary;
import com.trendee.workbench.dto.ApiDtos.ValidationView;
import com.trendee.workbench.model.AnomalyCandidate;
import com.trendee.workbench.model.AnomalyStatus;
import com.trendee.workbench.model.SeedModels.AnalysisResultRow;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.CollectionRecordRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.SeedModels.IntentRow;
import com.trendee.workbench.model.SeedModels.RecoveryFixtureRow;
import com.trendee.workbench.model.SeedModels.TaskAttemptRow;
import com.trendee.workbench.model.TaskEvaluation;
import com.trendee.workbench.model.TaskFilter;
import com.trendee.workbench.model.ValidationResult;
import com.trendee.workbench.mapper.JobMapper;
import com.trendee.workbench.service.TaskFactService.TaskFactIndex;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 任务列表与详情服务：在内存中完成筛选、分页和 DTO 组装。
 * 所有筛选都基于 TaskFactService 的统一评估结果，避免列表与总览/巡检口径分叉。
 */
@Service
public class TaskQueryService {

    private final TaskFactService taskFactService;
    private final AnomalyDetector anomalyDetector;
    private final EvidenceValidator evidenceValidator;
    private final JobMapper jobMapper;
    private final ViewMapper viewMapper;

    public TaskQueryService(TaskFactService taskFactService, AnomalyDetector anomalyDetector,
            EvidenceValidator evidenceValidator, JobMapper jobMapper, ViewMapper viewMapper) {
        this.taskFactService = taskFactService;
        this.anomalyDetector = anomalyDetector;
        this.evidenceValidator = evidenceValidator;
        this.jobMapper = jobMapper;
        this.viewMapper = viewMapper;
    }

    /**
     * 任务分页查询：支持基础维度、有效状态、最新状态、异常类型与关键字搜索。
     * 先过滤排序再切片，保证 total/totalPages 与筛选条件一致。
     */
    public PageResult<TaskSummary> list(TaskFilter rawFilter, int page, int size) {
        // 1. 规范化筛选与分页参数（size 限制在 1~200）
        TaskFilter filter = rawFilter.normalized();
        int safePage = Math.max(1, page);
        int safeSize = Math.min(200, Math.max(1, size));
        TaskFactIndex index = taskFactService.loadIndex();
        List<TaskEvaluation> evaluations = taskFactService.evaluateAll(index);
        LocalDateTime asOf = LocalDateTime.now();

        // 2. 逐任务应用维度、关键字、有效状态、最新状态与异常类型过滤
        List<TaskSummary> summaries = new ArrayList<>();
        for (TaskEvaluation evaluation : evaluations) {
            if (!matchesBasic(evaluation.task(), filter)) {
                continue;
            }
            if (filter.q() != null && !matchesQuery(evaluation, index, filter.q())) {
                continue;
            }
            if (filter.valid() != null && evaluation.validCompleted() != filter.valid()) {
                continue;
            }
            if (filter.latestState() != null && !matchesLatestState(evaluation, filter.latestState())) {
                continue;
            }
            List<String> activeTypes = activeAnomalyTypes(evaluation, index, asOf);
            if (filter.anomalyType() != null && !activeTypes.contains(filter.anomalyType().toLowerCase(Locale.ROOT))) {
                continue;
            }
            summaries.add(toSummary(evaluation, index, activeTypes));
        }
        // 3. 按 taskKey 稳定排序，再按分页参数切片返回
        summaries.sort(Comparator.comparing(TaskSummary::taskKey));

        long total = summaries.size();
        int totalPages = total == 0 ? 0 : (int) ((total + safeSize - 1) / safeSize);
        long fromLong = (long) (safePage - 1) * safeSize;
        int from = fromLong >= total ? summaries.size() : (int) fromLong;
        int to = Math.min(from + safeSize, summaries.size());
        List<TaskSummary> items = from >= to ? List.of() : List.copyOf(summaries.subList(from, to));
        return new PageResult<>(items, safePage, safeSize, total, totalPages);
    }

    /**
     * 任务详情：保留全部历史 attempt/capture/analysis 版本，
     * 对每条 analysis 标注证据/引用校验结果与是否已被更高版本取代。
     */
    public TaskDetailView detail(String taskKey) {
        // 1. 加载并评估目标任务，不存在时抛出 404
        TaskFactIndex index = taskFactService.loadIndex();
        TaskEvaluation evaluation = taskFactService.requireEvaluation(taskKey, index);

        // 2. 组装任务、资产、意图与最新有效性摘要
        ExpectedTaskRow task = evaluation.task();
        AssetRow asset = index.assetsById().get(task.assetId());
        IntentRow intent = index.intentsById().get(task.intentId());

        List<String> anomalyTypes = activeAnomalyTypes(evaluation, index, LocalDateTime.now());
        // 3. 转换历史 attempt/capture/analysis（含单条校验与版本取代标记）
        List<TaskAttemptView> attempts = evaluation.attempts().stream().map(this::attemptView).toList();
        List<CollectionRecordView> captures = evaluation.captures().stream().map(this::captureView).toList();
        List<AnalysisResultView> analyses = evaluation.analyses().stream()
                .map(result -> analysisView(result, evaluation, index))
                .toList();

        // 4. 附加恢复输入、恢复动作与异步 job 记录
        RecoveryFixtureRow fixture = index.recoveryByTask().get(taskKey);
        RecoveryFixtureView recoveryFixture = fixture == null
                ? new RecoveryFixtureView(taskKey, null, null, null, null, false, null)
                : new RecoveryFixtureView(fixture.taskKey(), fixture.recoveryMode(), fixture.sourceUrl(),
                        fixture.expectedMentioned(), fixture.notes(), true, fixture.rawAnswer());

        var recoveryActions = jobMapper.findRecoveryActionsByTask(taskKey).stream()
                .map(viewMapper::recoveryActionView).toList();
        var jobs = jobMapper.findJobsByTask(taskKey).stream().map(viewMapper::jobView).toList();

        return new TaskDetailView(
                expectedTaskView(task),
                asset == null ? null : assetView(asset),
                intent == null ? null : intentView(intent),
                validationView(evaluation.latestValidation()),
                evaluation.attemptCount(),
                evaluation.captures().size(),
                evaluation.analyses().size(),
                anomalyTypes,
                attempts,
                captures,
                analyses,
                recoveryFixture,
                recoveryActions,
                jobs);
    }

    private TaskSummary toSummary(TaskEvaluation evaluation, TaskFactIndex index, List<String> anomalyTypes) {
        ExpectedTaskRow task = evaluation.task();
        AssetRow asset = index.assetsById().get(task.assetId());
        IntentRow intent = index.intentsById().get(task.intentId());
        TaskAttemptRow latestAttempt = evaluation.latestAttempt();
        return new TaskSummary(
                task.taskKey(),
                task.assetId(),
                asset == null ? null : asset.assetName(),
                task.brandId(),
                asset == null ? null : asset.brandName(),
                task.platform(),
                task.businessDate(),
                task.intentId(),
                intent == null ? null : intent.intentType(),
                task.question(),
                task.analysisDueAt(),
                task.priority(),
                latestAttempt == null ? null : latestAttempt.state(),
                latestAttempt == null ? null : latestAttempt.attemptNo(),
                evaluation.attemptCount(),
                latestAttempt == null ? null : latestAttempt.errorCode(),
                latestAttempt == null ? null : latestAttempt.finishedAt(),
                evaluation.captures().size(),
                evaluation.analyses().size(),
                evaluation.validCompleted(),
                evaluation.mentioned(),
                anomalyTypes);
    }

    private List<String> activeAnomalyTypes(TaskEvaluation evaluation, TaskFactIndex index, LocalDateTime asOf) {
        Set<String> types = new LinkedHashSet<>();
        for (AnomalyCandidate candidate : anomalyDetector.detectTaskAnomalies(evaluation, index.capturesById(), asOf)) {
            if (AnomalyStatus.OPEN.name().equals(candidate.status())) {
                types.add(candidate.type().code());
            }
        }
        List<String> sorted = new ArrayList<>(types);
        sorted.sort(String::compareTo);
        return List.copyOf(sorted);
    }

    private AnalysisResultView analysisView(AnalysisResultRow result, TaskEvaluation evaluation, TaskFactIndex index) {
        CollectionRecordRow capture = index.capturesById().get(result.captureId());
        ValidationResult validation = evidenceValidator.validate(result, capture);
        AnalysisResultRow latest = evaluation.latestAnalysis();
        boolean superseded = latest != null
                && result.resultVersion() != null
                && latest.resultVersion() != null
                && result.resultVersion() < latest.resultVersion();
        return new AnalysisResultView(
                result.resultId(),
                result.taskKey(),
                result.captureId(),
                result.modelMode(),
                result.modelName(),
                Boolean.TRUE.equals(result.brandMentioned()),
                Boolean.TRUE.equals(result.recommended()),
                result.sentiment(),
                result.citationUrls() == null ? List.of() : List.copyOf(result.citationUrls()),
                result.evidenceText(),
                result.summary(),
                result.riskFlags() == null ? List.of() : List.copyOf(result.riskFlags()),
                result.analyzedAt(),
                result.resultVersion() == null ? 0 : result.resultVersion(),
                validation.evidenceValid(),
                validation.citationValid(),
                superseded,
                validation.issues());
    }

    private boolean matchesLatestState(TaskEvaluation evaluation, String expectedState) {
        TaskAttemptRow latest = evaluation.latestAttempt();
        String actual = latest == null ? "missing" : latest.state();
        return expectedState.equalsIgnoreCase(actual);
    }

    private boolean matchesQuery(TaskEvaluation evaluation, TaskFactIndex index, String q) {
        ExpectedTaskRow task = evaluation.task();
        AssetRow asset = index.assetsById().get(task.assetId());
        IntentRow intent = index.intentsById().get(task.intentId());
        String haystack = String.join(" ",
                nullSafe(task.taskKey()), nullSafe(task.assetId()), nullSafe(task.brandId()),
                nullSafe(task.platform()), nullSafe(task.businessDate()), nullSafe(task.question()),
                asset == null ? "" : nullSafe(asset.assetName()),
                asset == null ? "" : nullSafe(asset.brandName()),
                intent == null ? "" : nullSafe(intent.intentType()))
                .toLowerCase(Locale.ROOT);
        return haystack.contains(q.toLowerCase(Locale.ROOT));
    }

    private boolean matchesBasic(ExpectedTaskRow task, TaskFilter filter) {
        if (filter.brandId() != null && !filter.brandId().equals(task.brandId())) {
            return false;
        }
        if (filter.assetId() != null && !filter.assetId().equals(task.assetId())) {
            return false;
        }
        if (filter.platform() != null && !filter.platform().equals(task.platform())) {
            return false;
        }
        return filter.date() == null || filter.date().equals(task.businessDate());
    }

    private TaskAttemptView attemptView(TaskAttemptRow row) {
        return new TaskAttemptView(
                row.attemptId(),
                row.taskKey(),
                row.attemptNo() == null ? 0 : row.attemptNo(),
                row.state(),
                row.queuedAt(),
                row.finishedAt(),
                row.retryCount() == null ? 0 : row.retryCount(),
                row.errorCode(),
                row.workerId(),
                row.sourceMode());
    }

    private CollectionRecordView captureView(CollectionRecordRow row) {
        return new CollectionRecordView(
                row.captureId(),
                row.taskKey(),
                row.rawAnswer(),
                row.sourceUrl(),
                row.sourceKind(),
                row.capturedAt(),
                row.httpStatus(),
                Boolean.TRUE.equals(row.payloadValid()));
    }

    private ValidationView validationView(ValidationResult validation) {
        return new ValidationView(
                validation.captureValid(),
                validation.evidenceValid(),
                validation.citationValid(),
                validation.validResult(),
                validation.issues());
    }

    private ExpectedTaskView expectedTaskView(ExpectedTaskRow task) {
        return new ExpectedTaskView(task.taskKey(), task.assetId(), task.brandId(), task.tenantId(),
                task.intentId(), task.platform(), task.businessDate(), task.question(),
                task.analysisDueAt(), task.priority());
    }

    private AssetView assetView(AssetRow asset) {
        return new AssetView(asset.assetId(), asset.assetType(), asset.assetName(), asset.brandId(),
                asset.brandName(), asset.industry(), asset.officialDomain(), asset.referenceClaim(),
                Boolean.TRUE.equals(asset.active()), asset.tenantId());
    }

    private IntentView intentView(IntentRow intent) {
        return new IntentView(intent.intentId(), intent.assetId(), intent.intentType(), intent.question(),
                intent.scenario(), intent.language());
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
