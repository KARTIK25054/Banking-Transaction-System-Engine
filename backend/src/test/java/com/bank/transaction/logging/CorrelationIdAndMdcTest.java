package com.bank.transaction.logging;

import com.bank.transaction.concurrency.ConcurrentTransactionExecutor;
import com.bank.transaction.config.LoggingConfig;
import com.bank.transaction.config.MdcLoggingFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Correlation ID & Concurrent MDC Context Isolation Tests")
class CorrelationIdAndMdcTest {

    private MdcLoggingFilter filter;

    @BeforeEach
    void setUp() {
        MDC.clear();
        filter = new MdcLoggingFilter();
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("Should generate CORR-* ID when header missing, propagate in chain, echo in response, and clear MDC")
    void doFilter_MissingHeader_GeneratesPropagatesAndClearsMdc() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/transactions/transfer");
        MockHttpServletResponse res = new MockHttpServletResponse();
        AtomicReference<String> insideChainCorrelationId = new AtomicReference<>();

        FilterChain chain = (request, response) -> {
            insideChainCorrelationId.set(MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY));
            MDC.put(MdcLoggingFilter.MDC_TXN_ID_KEY, "TXN-CLEANUP-CHECK");
        };

        filter.doFilter(req, res, chain);

        assertNotNull(insideChainCorrelationId.get());
        assertTrue(insideChainCorrelationId.get().startsWith("CORR-"));
        assertEquals(insideChainCorrelationId.get(), res.getHeader(MdcLoggingFilter.CORRELATION_ID_HEADER));
        assertNull(MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY));
        assertNull(MDC.get(MdcLoggingFilter.MDC_TXN_ID_KEY));
    }

    @Test
    @DisplayName("Should preserve valid incoming X-Correlation-Id header and sanitize injection attempts")
    void doFilter_ValidAndMalformedHeaders_HandledSafely() throws Exception {
        MockHttpServletRequest validReq = new MockHttpServletRequest("GET", "/api/accounts");
        validReq.addHeader(MdcLoggingFilter.CORRELATION_ID_HEADER, "CORR-EXT-7788");
        MockHttpServletResponse validRes = new MockHttpServletResponse();

        filter.doFilter(validReq, validRes, (r, s) ->
                assertEquals("CORR-EXT-7788", MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY)));
        assertEquals("CORR-EXT-7788", validRes.getHeader(MdcLoggingFilter.CORRELATION_ID_HEADER));

        MockHttpServletRequest maliciousReq = new MockHttpServletRequest("GET", "/api/accounts");
        maliciousReq.addHeader(MdcLoggingFilter.CORRELATION_ID_HEADER, "bad\r\nforged-log-line");
        MockHttpServletResponse maliciousRes = new MockHttpServletResponse();

        filter.doFilter(maliciousReq, maliciousRes, (r, s) -> {});
        String returned = maliciousRes.getHeader(MdcLoggingFilter.CORRELATION_ID_HEADER);
        assertNotNull(returned);
        assertFalse(returned.contains("\n"));
        assertTrue(returned.startsWith("CORR-"));
    }

    @Test
    @DisplayName("Should clear MDC even when downstream filter chain throws an exception")
    void doFilter_DownstreamException_StillCleansMdc() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/loans");
        MockHttpServletResponse res = new MockHttpServletResponse();

        assertThrows(IllegalStateException.class, () ->
                filter.doFilter(req, res, (r, s) -> {
                    throw new IllegalStateException("Downstream crash");
                }));

        assertNull(MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY));
        assertNull(MDC.get(MdcLoggingFilter.MDC_REQUEST_URI_KEY));
    }

    @Test
    @DisplayName("Should isolate correlation IDs across parallel HTTP requests without cross-thread leakage")
    void concurrentRequests_DoNotLeakMdcBetweenThreads() throws Exception {
        int requests = 16;
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch barrier = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < requests; i++) {
            final String expectedCorr = "CORR-REQ-" + i;
            futures.add(pool.submit(() -> {
                barrier.await();
                MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/transactions/" + expectedCorr);
                req.addHeader(MdcLoggingFilter.CORRELATION_ID_HEADER, expectedCorr);
                MockHttpServletResponse res = new MockHttpServletResponse();

                AtomicReference<String> observed = new AtomicReference<>();
                filter.doFilter(req, res, (r, s) -> observed.set(MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY)));

                return expectedCorr.equals(observed.get())
                        && expectedCorr.equals(res.getHeader(MdcLoggingFilter.CORRELATION_ID_HEADER))
                        && MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY) == null;
            }));
        }

        barrier.countDown();
        for (Future<Boolean> f : futures) {
            assertTrue(f.get(10, TimeUnit.SECONDS));
        }
        pool.shutdownNow();
    }

    @Test
    @DisplayName("Should propagate MDC correlationId into async workers and restore thread context cleanly")
    void asyncExecutors_PropagateAndClearMdc() throws Exception {
        TaskDecorator decorator = new LoggingConfig().mdcTaskDecorator();
        ExecutorService singleWorker = Executors.newSingleThreadExecutor();
        ConcurrentTransactionExecutor txExecutor = new ConcurrentTransactionExecutor(2, 10);

        try {
            MDC.put(MdcLoggingFilter.MDC_CORRELATION_ID_KEY, "CORR-ASYNC-1");
            MDC.put(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY, "SIM-ASYNC-99");

            // Verify Spring TaskDecorator propagation
            AtomicReference<String> seenInDecorator = new AtomicReference<>();
            Runnable decorated = decorator.decorate(() ->
                    seenInDecorator.set(MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY) + "|" + MDC.get(MdcLoggingFilter.MDC_SIMULATION_RUN_ID_KEY)));
            MDC.clear();
            singleWorker.submit(decorated).get(5, TimeUnit.SECONDS);
            assertEquals("CORR-ASYNC-1|SIM-ASYNC-99", seenInDecorator.get());

            // Verify worker thread MDC is clean afterwards
            Future<String> leftoverCheck = singleWorker.submit(() -> MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY));
            assertNull(leftoverCheck.get(5, TimeUnit.SECONDS));

            // Verify ConcurrentTransactionExecutor propagation
            MDC.put(MdcLoggingFilter.MDC_CORRELATION_ID_KEY, "CORR-TX-EXEC");
            String result = txExecutor.submit(() -> MDC.get(MdcLoggingFilter.MDC_CORRELATION_ID_KEY)).get(5, TimeUnit.SECONDS);
            assertEquals("CORR-TX-EXEC", result);
        } finally {
            txExecutor.destroy();
            singleWorker.shutdownNow();
            MDC.clear();
        }
    }
}
