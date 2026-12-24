package com.trendee.workbench.controller;

import com.trendee.workbench.common.ApiResponse;
import com.trendee.workbench.dto.ApiDtos.RecoveryActionView;
import com.trendee.workbench.dto.ApiDtos.RecoveryStartResponse;
import com.trendee.workbench.service.RecoveryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 异常恢复接口：用 recovery_fixtures 模拟补采和重新分析，异步记录前后状态。
@RestController
@RequestMapping("/api")
public class RecoveryController {

    private final RecoveryService recoveryService;

    public RecoveryController(RecoveryService recoveryService) {
        this.recoveryService = recoveryService;
    }

    // 同 key、已有活跃恢复任务、或任务已有效完成时返回已有结果，不新增 attempt。
    @PostMapping("/tasks/{taskKey}/recover")
    public ResponseEntity<ApiResponse<RecoveryStartResponse>> recover(
            @PathVariable String taskKey,
            @RequestParam(required = false) String anomalyId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        RecoveryStartResponse response = recoveryService.startRecovery(taskKey, anomalyId, idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.accepted(response));
    }

    @GetMapping("/recovery-actions/{actionId}")
    public ApiResponse<RecoveryActionView> getAction(@PathVariable String actionId) {
        return ApiResponse.ok(recoveryService.getAction(actionId));
    }
}
