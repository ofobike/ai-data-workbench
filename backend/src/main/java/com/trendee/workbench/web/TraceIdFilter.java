package com.trendee.workbench.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 全链路请求追踪过滤器：
 * 1) 优先复用上游传入的 X-Trace-Id / X-Request-Id（限制长度与字符集防日志注入），否则生成 12 位短 UUID；
 * 2) 把 traceId 写入 MDC，使 Logback pattern 中 %X{traceId} 自动输出；
 * 3) 写入响应头 X-Trace-Id，并与 ApiResponse.traceId 保持一致；
 * 4) 记录每个请求的方法、URI、状态码与耗时；
 * 5) 异步任务通过 MdcTaskDecorator 继承当前请求的 traceId。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String TRACE_ID_REQUEST_HEADER = "X-Request-Id";
    public static final String TRACE_ID_MDC_KEY = "traceId";

    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);
    // 仅允许常见安全字符，避免换行等注入日志内容；最长 64 字符
    private static final Pattern TRACE_ID_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        MDC.put(TRACE_ID_MDC_KEY, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        long startedAt = System.currentTimeMillis();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = System.currentTimeMillis() - startedAt;
            // 日志 pattern 中已包含 [%X{traceId}]，这里只记录请求摘要，避免重复输出 traceId
            log.info("请求 {} {} 完成：状态码={}，耗时={}ms",
                    request.getMethod(), request.getRequestURI(), response.getStatus(), durationMs);
            MDC.remove(TRACE_ID_MDC_KEY);
        }
    }

    /**
     * 优先读取上游链路追踪头，不属于合法字符集时回退生成新 ID，保证每个请求都有 traceId。
     */
    private String resolveTraceId(HttpServletRequest request) {
        String incoming = request.getHeader(TRACE_ID_HEADER);
        if (incoming == null || incoming.isBlank()) {
            incoming = request.getHeader(TRACE_ID_REQUEST_HEADER);
        }
        if (incoming != null && TRACE_ID_PATTERN.matcher(incoming).matches()) {
            return incoming;
        }
        return UUID.randomUUID().toString().substring(0, 12);
    }
}
