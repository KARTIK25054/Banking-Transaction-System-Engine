package com.bank.transaction.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Filter that populates the SLF4J MDC (Mapped Diagnostic Context) with validated correlation IDs,
 * request paths, and client metadata for unified tracing across HTTP requests and async workers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MdcLoggingFilter extends OncePerRequestFilter {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String MDC_CORRELATION_ID_KEY = "correlationId";
    public static final String MDC_CLIENT_IP_KEY = "clientIp";
    public static final String MDC_REQUEST_URI_KEY = "requestUri";
    public static final String MDC_TXN_ID_KEY = "txnId";
    public static final String MDC_TRANSACTION_REF_KEY = "transactionReference";
    public static final String MDC_TRANSACTION_TYPE_KEY = "transactionType";
    public static final String MDC_OP_TYPE_KEY = "opType";
    public static final String MDC_ACCOUNT_ID_KEY = "accountId";
    public static final String MDC_PROCESSING_TIME_KEY = "processingTimeMs";
    public static final String MDC_DURATION_MS_KEY = "durationMs";
    public static final String MDC_SIMULATION_RUN_ID_KEY = "simulationRunId";

    private static final Pattern SAFE_CORRELATION_ID = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String correlationId = resolveOrGenerateCorrelationId(request.getHeader(CORRELATION_ID_HEADER));

            MDC.put(MDC_CORRELATION_ID_KEY, correlationId);
            MDC.put(MDC_CLIENT_IP_KEY, getClientIp(request));
            MDC.put(MDC_REQUEST_URI_KEY, request.getRequestURI());

            response.setHeader(CORRELATION_ID_HEADER, correlationId);

            filterChain.doFilter(request, response);
        } finally {
            clearRequestContext();
        }
    }

    /**
     * Validates an incoming correlation ID against safe characters/length to prevent log injection,
     * generating a fresh CORR-* identifier when absent or invalid.
     */
    public static String resolveOrGenerateCorrelationId(String candidate) {
        if (candidate != null) {
            String trimmed = candidate.trim();
            if (SAFE_CORRELATION_ID.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        return "CORR-" + UUID.randomUUID().toString().substring(0, 12);
    }

    public static void clearRequestContext() {
        MDC.remove(MDC_CORRELATION_ID_KEY);
        MDC.remove(MDC_CLIENT_IP_KEY);
        MDC.remove(MDC_REQUEST_URI_KEY);
        MDC.remove(MDC_TXN_ID_KEY);
        MDC.remove(MDC_TRANSACTION_REF_KEY);
        MDC.remove(MDC_TRANSACTION_TYPE_KEY);
        MDC.remove(MDC_OP_TYPE_KEY);
        MDC.remove(MDC_ACCOUNT_ID_KEY);
        MDC.remove(MDC_PROCESSING_TIME_KEY);
        MDC.remove(MDC_DURATION_MS_KEY);
        MDC.remove(MDC_SIMULATION_RUN_ID_KEY);
    }

    private String getClientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isEmpty()) {
            return xf.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
