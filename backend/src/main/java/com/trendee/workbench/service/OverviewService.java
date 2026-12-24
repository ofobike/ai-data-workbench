package com.trendee.workbench.service;

import com.trendee.workbench.dto.ApiDtos.AssetOption;
import com.trendee.workbench.dto.ApiDtos.BreakdownItem;
import com.trendee.workbench.dto.ApiDtos.DimensionsView;
import com.trendee.workbench.dto.ApiDtos.OverviewResponse;
import com.trendee.workbench.model.AnomalyCandidate;
import com.trendee.workbench.model.AnomalyStatus;
import com.trendee.workbench.model.SeedModels.AssetRow;
import com.trendee.workbench.model.SeedModels.ExpectedTaskRow;
import com.trendee.workbench.model.TaskEvaluation;
import com.trendee.workbench.model.TaskFilter;
import com.trendee.workbench.mapper.TaskQueryMapper;
import com.trendee.workbench.service.TaskFactService.TaskFactIndex;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

/**
 * 总览服务：根据筛选条件过滤应有任务，实时计算完成率、提及率与异常统计。
 * 提及率分母固定为“有效完成数”，与聚合快照巡检使用同一口径。
 */
@Service
public class OverviewService {

    private final TaskQueryMapper taskQueryMapper;
    private final TaskFactService taskFactService;
    private final AnomalyDetector anomalyDetector;

    public OverviewService(TaskQueryMapper taskQueryMapper, TaskFactService taskFactService,
            AnomalyDetector anomalyDetector) {
        this.taskQueryMapper = taskQueryMapper;
        this.taskFactService = taskFactService;
        this.anomalyDetector = anomalyDetector;
    }

    /** 提供前端级联筛选所需的品牌、资产、平台、日期选项。 */
    public DimensionsView dimensions() {
        List<AssetRow> assets = taskQueryMapper.findAllAssets();
        List<AssetOption> assetOptions = assets.stream().map(this::option).toList();
        List<AssetOption> brands = assets.stream()
                .filter(asset -> "brand".equalsIgnoreCase(asset.assetType()))
                .map(this::option)
                .toList();
        List<ExpectedTaskRow> tasks = taskQueryMapper.findAllExpectedTasks();
        List<String> platforms = new ArrayList<>(new TreeSet<>(tasks.stream().map(ExpectedTaskRow::platform).toList()));
        List<String> dates = new ArrayList<>(new TreeSet<>(tasks.stream().map(ExpectedTaskRow::businessDate).toList()));
        return new DimensionsView(brands, assetOptions, platforms, dates);
    }

    /**
     * 总览指标：
     * - validCompleted：最新有效完成数；
     * - anomalyTasks：存在 OPEN 异常的任务去重数（可与有效完成重叠）；
     * - incompleteTasks：expectedTasks - validCompleted；
     * - byPlatform/byBrand/byDate：当前筛选范围内的对比指标。
     */
    public OverviewResponse overview(TaskFilter rawFilter) {
        // 1. 规范化筛选条件，加载全部事实并过滤出目标任务
        TaskFilter filter = rawFilter.normalized();
        TaskFactIndex index = taskFactService.loadIndex();
        List<TaskEvaluation> allEvaluations = taskFactService.evaluateAll(index);
        List<TaskEvaluation> evaluations = allEvaluations.stream()
                .filter(evaluation -> matches(evaluation.task(), filter))
                .toList();

        // 2. 逐任务统计有效完成/提及，并检测任务级 OPEN 异常
        LocalDateTime asOf = LocalDateTime.now();
        Map<String, Integer> anomalyCountsByType = new LinkedHashMap<>();
        java.util.Set<String> anomalyTasks = new java.util.HashSet<>();
        int validCompleted = 0;
        int mentionedCount = 0;
        for (TaskEvaluation evaluation : evaluations) {
            if (evaluation.validCompleted()) {
                validCompleted++;
                if (evaluation.mentioned()) {
                    mentionedCount++;
                }
            }
            List<AnomalyCandidate> taskAnomalies = anomalyDetector.detectTaskAnomalies(
                    evaluation, index.capturesById(), asOf);
            boolean hasOpenAnomaly = false;
            for (AnomalyCandidate candidate : taskAnomalies) {
                if (!AnomalyStatus.OPEN.name().equals(candidate.status())) {
                    continue;
                }
                hasOpenAnomaly = true;
                anomalyCountsByType.merge(candidate.type().code(), 1, Integer::sum);
            }
            if (hasOpenAnomaly) {
                anomalyTasks.add(evaluation.task().taskKey());
            }
        }

        // 3. 计算总体完成率与提及率（提及率分母固定为有效完成数）
        long expectedTasks = evaluations.size();
        long incompleteTasks = Math.max(0, expectedTasks - validCompleted);
        double completionRate = expectedTasks == 0 ? 0.0 : round4((double) validCompleted / expectedTasks);
        Double mentionRate = validCompleted == 0 ? null : round4((double) mentionedCount / validCompleted);

        // 4. 汇总异常类型分布并生成平台/品牌/日期对比指标
        Map<String, Long> anomalyBreakdown = new LinkedHashMap<>();
        anomalyCountsByType.forEach((type, count) -> anomalyBreakdown.put(type, count.longValue()));

        return new OverviewResponse(
                expectedTasks,
                validCompleted,
                incompleteTasks,
                anomalyTasks.size(),
                completionRate,
                mentionedCount,
                mentionRate,
                breakdowns(evaluations, evaluation -> evaluation.task().platform(), key -> key),
                breakdowns(evaluations, evaluation -> evaluation.task().brandId(), key -> brandLabel(index, key)),
                breakdowns(evaluations, evaluation -> evaluation.task().businessDate(), key -> key),
                anomalyBreakdown);
    }

    private List<BreakdownItem> breakdowns(List<TaskEvaluation> evaluations,
            java.util.function.Function<TaskEvaluation, String> keyFn,
            java.util.function.Function<String, String> labelFn) {
        Map<String, List<TaskEvaluation>> grouped = new TreeMap<>();
        for (TaskEvaluation evaluation : evaluations) {
            grouped.computeIfAbsent(keyFn.apply(evaluation), key -> new ArrayList<>()).add(evaluation);
        }
        List<BreakdownItem> result = new ArrayList<>();
        grouped.forEach((key, group) -> {
            long expected = group.size();
            long valid = group.stream().filter(TaskEvaluation::validCompleted).count();
            long mentioned = group.stream().filter(TaskEvaluation::mentioned).count();
            double completionRate = expected == 0 ? 0.0 : round4((double) valid / expected);
            Double mentionRate = valid == 0 ? null : round4((double) mentioned / valid);
            result.add(new BreakdownItem(key, labelFn.apply(key), expected, valid, completionRate, mentioned, mentionRate));
        });
        return result;
    }

    private String brandLabel(TaskFactIndex index, String brandId) {
        AssetRow brand = index.assetsById().get(brandId);
        return brand == null || brand.brandName() == null || brand.brandName().isBlank() ? brandId : brand.brandName();
    }

    private AssetOption option(AssetRow asset) {
        return new AssetOption(asset.assetId(), asset.assetType(), asset.assetName(), asset.brandId(), asset.brandName());
    }

    private static boolean matches(ExpectedTaskRow task, TaskFilter filter) {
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

    private static double round4(double value) {
        return Math.round(value * 10000d) / 10000d;
    }
}
