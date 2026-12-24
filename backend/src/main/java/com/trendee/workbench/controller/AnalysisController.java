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

// 重新解析接口：提交后立即返回 202，前端轮询 /api/jobs/{jobId}。
@RestController
@RequestMapping("/api")
public class AnalysisController {

    private final AnalysisJobService analysisJobService;

    public AnalysisController(AnalysisJobService analysisJobService) {
        this.analysisJobService = analysisJobService;
    }

    // 同 Idempotency-Key 或同 capture 已有活跃 job 时直接复用，reused=true。
    @PostMapping("/captures/{captureId}/reanalyze")
    public ResponseEntity<ApiResponse<ReanalyzeResponse>> reanalyze(
            @PathVariable String captureId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        ReanalyzeResponse response = analysisJobService.startReparse(captureId, idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.accepted(response));
    }

    @GetMapping("/jobs/{jobId}")
    public ApiResponse<JobView> getJob(@PathVariable String jobId) {
        return ApiResponse.ok(analysisJobService.getJob(jobId));
    }
}
