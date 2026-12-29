package com.campuscare.ai.service;

import org.springframework.http.HttpStatus;

public class AiRateLimitException extends AiAnalysisException {

    public AiRateLimitException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED", "Too many complaint analysis requests");
    }
}
