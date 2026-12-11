package com.senac.estoque.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class PdfProcessingGuard {
    private final Semaphore processingSlots;
    private final int maxRequestsPerWindow;
    private final long windowMillis;
    private final int maxTrackedUsers;
    private final Clock clock;
    private final Map<String, UsageWindow> usageByUser = new LinkedHashMap<>();

    @Autowired
    public PdfProcessingGuard(
            @Value("${app.reports.pdf.max-concurrent:1}") int maxConcurrent,
            @Value("${app.reports.pdf.max-uploads-per-window:10}") int maxRequestsPerWindow,
            @Value("${app.reports.pdf.rate-window:10m}") Duration rateWindow,
            @Value("${app.reports.pdf.max-tracked-users:10000}") int maxTrackedUsers) {
        this(maxConcurrent, maxRequestsPerWindow, rateWindow, maxTrackedUsers, Clock.systemUTC());
    }

    PdfProcessingGuard(int maxConcurrent, int maxRequestsPerWindow, Duration rateWindow,
                       int maxTrackedUsers, Clock clock) {
        if (maxConcurrent < 1 || maxRequestsPerWindow < 1 || rateWindow.isZero()
                || rateWindow.isNegative() || maxTrackedUsers < 1) {
            throw new IllegalArgumentException("Invalid PDF processing limits.");
        }
        this.processingSlots = new Semaphore(maxConcurrent);
        this.maxRequestsPerWindow = maxRequestsPerWindow;
        this.windowMillis = rateWindow.toMillis();
        this.maxTrackedUsers = maxTrackedUsers;
        this.clock = clock;
    }

    public Lease acquire(String userKey) {
        if (!processingSlots.tryAcquire()) {
            throw new PdfProcessingLimitException(
                    "Outro PDF está sendo processado. Tente novamente em instantes.");
        }
        try {
            registerRequest(userKey);
            return new Lease(processingSlots);
        } catch (RuntimeException exception) {
            processingSlots.release();
            throw exception;
        }
    }

    private synchronized void registerRequest(String userKey) {
        long now = clock.millis();
        Iterator<Map.Entry<String, UsageWindow>> iterator = usageByUser.entrySet().iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().getValue().startedAt >= windowMillis) {
                iterator.remove();
            }
        }

        String key = userKey == null || userKey.isBlank() ? "unknown" : userKey;
        UsageWindow window = usageByUser.get(key);
        if (window == null) {
            if (usageByUser.size() >= maxTrackedUsers) {
                throw new PdfProcessingLimitException(
                        "O serviço atingiu temporariamente o limite de solicitações. Tente mais tarde.");
            }
            usageByUser.put(key, new UsageWindow(now, 1));
            return;
        }
        if (window.requests >= maxRequestsPerWindow) {
            throw new PdfProcessingLimitException(
                    "Limite de processamento de PDFs atingido. Tente novamente mais tarde.");
        }
        window.requests++;
    }

    private static final class UsageWindow {
        private final long startedAt;
        private int requests;

        private UsageWindow(long startedAt, int requests) {
            this.startedAt = startedAt;
            this.requests = requests;
        }
    }

    public static final class Lease implements AutoCloseable {
        private final Semaphore slots;
        private final AtomicBoolean closed = new AtomicBoolean();

        private Lease(Semaphore slots) {
            this.slots = slots;
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                slots.release();
            }
        }
    }
}
