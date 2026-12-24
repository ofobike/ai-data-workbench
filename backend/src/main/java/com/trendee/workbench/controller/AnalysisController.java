package com.trendee.workbench.controller;

import com.trendee.workbench.common.ApiResponse;
import com.trendee.workbench.dto.ApiDtos.JobView;
import com.trendee.workbench.dto.ApiDtos.ReanalyzeResponse;
import com.trendee.workbench.service.AnalysisJobService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 重新解析接口：提交后立即返回 202 与 jobId，前端轮询 /api/jobs/{jobId} 查看异步状态。
 * 支持 Idempotency-Key 请求头防止双击/重放产生重复解析任务。
 */
@RestController
@RequestMapping("/api")
public class AnalysisController {

    private final AnalysisJobService analysisJobService;

    public AnalysisController(AnalysisJobService analysisJobService) {
        this.analysisJobService = analysisJobService;
    }

    /**
     * 对指定原始回答触发重新解析。
     * 若同 key 或同 capture 已有活跃 job，直接返回已有 job（reused=true）。
     */
    @PostMapping("/captures/{captureId}/reanalyze")
    public ResponseEntity<ApiResponse<ReanalyzeResponse>> reanalyze(
            @PathVariable String captureId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        ReanalyzeResponse response = analysisJobService.startReparse(captureId, idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.accepted(response));
    }

    /** 查询异步 job 状态：QUEUED / RUNNING / SUCCEEDED / FAILED 及失败原因。 */
    @GetMapping("/jobs/{jobId}")
    public ApiResponse<JobView> getJob(@PathVariable String jobId) {
        return ApiResponse.ok(analysisJobService.getJob(jobId));
    }
}
