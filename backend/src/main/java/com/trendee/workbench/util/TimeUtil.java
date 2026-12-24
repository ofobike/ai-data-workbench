package com.trendee.workbench.util;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

// 业务时间统一存 ISO_LOCAL_DATE_TIME 字符串，截到秒；解析时兼容不带秒的种子时间。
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
