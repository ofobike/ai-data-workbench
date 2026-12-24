package com.trendee.workbench.controller;

import com.trendee.workbench.common.ApiResponse;
import com.trendee.workbench.dto.ApiDtos.InspectionRunView;
import com.trendee.workbench.service.InspectionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 巡检接口：对比应有任务与有效结果，识别缺失/失败/超时/重复/证据/聚合快照等异常并持久化批次。
 */
@RestController
@RequestMapping("/api/inspections")
public class InspectionController {

    private final InspectionService inspectionService;

    public InspectionController(InspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    /**
     * 运行一次巡检并持久化 run 与异常明细。
     * asOf 不传默认当前时间；传入历史时间可验证 T+2 交付时间前不把 running/queued 误报为超时。
     */
    @PostMapping
    public ApiResponse<InspectionRunView> run(@RequestParam(required = false) String asOf) {
        return ApiResponse.ok(inspectionService.run(asOf));
    }

    /** 查询最近一次巡检批次及异常列表。 */
    @GetMapping("/latest")
    public ApiResponse<InspectionRunView> latest() {
        return ApiResponse.ok(inspectionService.latest());
    }

    /** 按 runId 查询指定巡检批次。 */
    @GetMapping("/{runId}")
    public ApiResponse<InspectionRunView> get(@PathVariable String runId) {
        return ApiResponse.ok(inspectionService.get(runId));
    }
}
