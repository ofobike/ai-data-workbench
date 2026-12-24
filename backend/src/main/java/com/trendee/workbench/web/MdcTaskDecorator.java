package com.trendee.workbench.web;

import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

// 把提交线程的 MDC(traceId) 复制到线程池线程；没有就生成 async- 前缀的 id。
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        Map<String, String> captured = MDC.getCopyOfContextMap();
        if (captured == null || captured.isEmpty()) {
            captured = Map.of(TraceIdFilter.TRACE_ID_MDC_KEY,
                    "async-" + UUID.randomUUID().toString().substring(0, 8));
        }
        final Map<String, String> context = captured;
        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            MDC.setContextMap(context);
            try {
                runnable.run();
            } finally {
                if (previous == null || previous.isEmpty()) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(previous);
                }
            }
        };
    }
}
