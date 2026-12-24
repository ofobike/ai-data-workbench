package com.trendee.workbench.model;

// 总览和列表共用的筛选条件；normalized() 会 trim 并把空串转成 null。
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
