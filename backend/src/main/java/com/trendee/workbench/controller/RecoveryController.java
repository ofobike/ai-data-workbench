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

/**
 * 异常恢复接口：使用 recovery_fixtures 执行离线补采 + 重新分析，异步记录前后状态。
 */
@RestController
@RequestMapping("/api")
public class RecoveryController {

    private final RecoveryService recoveryService;

    public RecoveryController(RecoveryService recoveryService) {
        this.recoveryService = recoveryService;
    }

    /**
     * 发起补采/重试（202）。同一 task 活跃恢复任务、相同 Idempotency-Key、或已恢复完成的任务都不会新增 attempt。
     */
    @PostMapping("/tasks/{taskKey}/recover")
    public ResponseEntity<ApiResponse<RecoveryStartResponse>> recover(
            @PathVariable String taskKey,
            @RequestParam(required = false) String anomalyId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        RecoveryStartResponse response = recoveryService.startRecovery(taskKey, anomalyId, idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.accepted(response));
    }

    /** 查询恢复动作状态以及 beforeState/afterState 快照。 */
    @GetMapping("/recovery-actions/{actionId}")
    public ApiResponse<RecoveryActionView> getAction(@PathVariable String actionId) {
        return ApiResponse.ok(recoveryService.getAction(actionId));
    }
}
