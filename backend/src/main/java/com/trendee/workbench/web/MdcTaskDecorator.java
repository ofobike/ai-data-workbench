package com.trendee.workbench.web;

import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

/**
 * 线程池任务装饰器：把提交任务线程的 MDC 上下文（traceId）复制到异步执行线程。
 * 这样 HTTP 请求触发的 reparse / recovery 异步日志仍带同一个 traceId，可与请求日志串联。
 * 如果提交线程本身没有 traceId（例如启动阶段），则生成一个 async- 前缀的独立 traceId。
 */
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
