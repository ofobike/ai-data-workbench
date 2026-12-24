package com.trendee.workbench.util;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 统一使用 ISO_LOCAL_DATE_TIME 字符串存业务时间，精度截断到秒。
 * 种子文件的 analysis_due_at 可能不带秒，LocalDateTime.parse 可以兼容处理。
 */
public final class TimeUtil {

    private TimeUtil() {
    }

    public static String now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
    }

    public static String format(LocalDateTime value) {
        return value.truncatedTo(ChronoUnit.SECONDS).toString();
    }

    public static LocalDateTime parseOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return LocalDateTime.parse(value);
    }
}
