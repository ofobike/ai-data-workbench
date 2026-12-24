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

/**
 * 总览与筛选维度接口；总览的所有指标都由后端基于明细实时计算，不接受前端传入假状态。
 */
@RestController
@RequestMapping("/api")
public class OverviewController {

    private final OverviewService overviewService;

    public OverviewController(OverviewService overviewService) {
        this.overviewService = overviewService;
    }

    /** 返回品牌、资产、平台、业务日期筛选项。 */
    @GetMapping("/meta/dimensions")
    public ApiResponse<DimensionsView> dimensions() {
        return ApiResponse.ok(overviewService.dimensions());
    }

    /** 支持按品牌/产品、平台、日期组合筛选，返回应有任务、有效完成、异常任务、完成率与提及率。 */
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
