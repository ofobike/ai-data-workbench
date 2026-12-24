package com.trendee.workbench.controller;

import com.trendee.workbench.common.ApiResponse;
import com.trendee.workbench.dto.ApiDtos.PageResult;
import com.trendee.workbench.dto.ApiDtos.TaskDetailView;
import com.trendee.workbench.dto.ApiDtos.TaskSummary;
import com.trendee.workbench.model.TaskFilter;
import com.trendee.workbench.service.TaskQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 任务列表与详情接口。
 * 业务键 task_key 包含 "|"，前端调用详情接口时需要对路径变量做 URL 编码（%7C）。
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskQueryService taskQueryService;

    public TaskController(TaskQueryService taskQueryService) {
        this.taskQueryService = taskQueryService;
    }

    /** 任务分页查询：筛选完成后按 taskKey 排序，返回最新执行状态、失败原因与有效完成标记。 */
    @GetMapping
    public ApiResponse<PageResult<TaskSummary>> list(
            @RequestParam(required = false) String brandId,
            @RequestParam(required = false) String assetId,
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String latestState,
            @RequestParam(required = false) String anomalyType,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean valid,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        TaskFilter filter = TaskFilter.list(brandId, assetId, platform, date,
                latestState, anomalyType, q, valid);
        return ApiResponse.ok(taskQueryService.list(filter, page, size));
    }

    /** 任务详情：原始回答、结构化分析版本、证据/引用校验、执行历史与恢复动作。 */
    @GetMapping("/{taskKey}")
    public ApiResponse<TaskDetailView> detail(@PathVariable String taskKey) {
        return ApiResponse.ok(taskQueryService.detail(taskKey));
    }
}
