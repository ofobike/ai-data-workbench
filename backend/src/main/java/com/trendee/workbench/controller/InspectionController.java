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

// 巡检接口：每次运行生成一条 inspection run 和对应异常明细。
@RestController
@RequestMapping("/api/inspections")
public class InspectionController {

    private final InspectionService inspectionService;

    public InspectionController(InspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    // 不传 asOf 时用当前时间；传历史时间主要用于复现 T+2 截止时间前后 stale 判定的差异。
    @PostMapping
    public ApiResponse<InspectionRunView> run(@RequestParam(required = false) String asOf) {
        return ApiResponse.ok(inspectionService.run(asOf));
    }

    @GetMapping("/latest")
    public ApiResponse<InspectionRunView> latest() {
        return ApiResponse.ok(inspectionService.latest());
    }

    @GetMapping("/{runId}")
    public ApiResponse<InspectionRunView> get(@PathVariable String runId) {
        return ApiResponse.ok(inspectionService.get(runId));
    }
}
