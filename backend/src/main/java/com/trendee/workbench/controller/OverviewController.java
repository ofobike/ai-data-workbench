package com.trendee.workbench.controller;

import com.trendee.workbench.common.ApiResponse;
import com.trendee.workbench.dto.ApiDtos.DimensionsView;
import com.trendee.workbench.dto.ApiDtos.OverviewResponse;
import com.trendee.workbench.model.TaskFilter;
import com.trendee.workbench.service.OverviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 总览和筛选维度接口，指标由后端按明细实时计算。
@RestController
@RequestMapping("/api")
public class OverviewController {

    private final OverviewService overviewService;

    public OverviewController(OverviewService overviewService) {
        this.overviewService = overviewService;
    }

    @GetMapping("/meta/dimensions")
    public ApiResponse<DimensionsView> dimensions() {
        return ApiResponse.ok(overviewService.dimensions());
    }

    @GetMapping("/overview")
    public ApiResponse<OverviewResponse> overview(
            @RequestParam(required = false) String brandId,
            @RequestParam(required = false) String assetId,
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String date) {
        TaskFilter filter = TaskFilter.overview(brandId, assetId, platform, date);
        return ApiResponse.ok(overviewService.overview(filter));
    }
}
