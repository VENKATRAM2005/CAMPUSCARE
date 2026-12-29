package com.campuscare.ai.service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AiAnalysisRateLimiter {

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final int maximumRequests;
    private final Duration windowDuration;

    public AiAnalysisRateLimiter(
            @Value("${app.ai.rate-limit.requests:10}") int maximumRequests,
            @Value("${app.ai.rate-limit.window:PT1M}") Duration windowDuration) {
        this.maximumRequests = Math.max(1, maximumRequests);
        this.windowDuration = windowDuration.isNegative() || windowDuration.isZero()
                ? Duration.ofMinutes(1)
                : windowDuration;
    }

    public boolean tryAcquire(String loginId) {
        Instant now = Instant.now();
        AtomicBoolean acquired = new AtomicBoolean();
        windows.compute(loginId, (key, current) -> {
            if (current == null || !now.isBefore(current.startedAt().plus(windowDuration))) {
                acquired.set(true);
                return new Window(now, 1);
            }
            if (current.requestCount() < maximumRequests) {
                acquired.set(true);
                return new Window(current.startedAt(), current.requestCount() + 1);
            }
            return current;
        });
        return acquired.get();
    }

    private record Window(Instant startedAt, int requestCount) {
    }
}
