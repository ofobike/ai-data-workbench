package com.trendee.workbench.model;

/** 总览与任务列表的统一筛选条件；normalized() 负责去除首尾空格并把空串转为 null。 */
public record TaskFilter(
        String brandId,
        String assetId,
        String platform,
        String date,
        String latestState,
        String anomalyType,
        String q,
        Boolean valid) {

    public static TaskFilter overview(String brandId, String assetId, String platform, String date) {
        return new TaskFilter(brandId, assetId, platform, date, null, null, null, null);
    }

    public static TaskFilter list(String brandId, String assetId, String platform, String date,
            String latestState, String anomalyType, String q, Boolean valid) {
        return new TaskFilter(brandId, assetId, platform, date, latestState, anomalyType, q, valid);
    }

    public TaskFilter normalized() {
        return new TaskFilter(clean(brandId), clean(assetId), clean(platform), clean(date),
                clean(latestState), clean(anomalyType), clean(q), valid);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
