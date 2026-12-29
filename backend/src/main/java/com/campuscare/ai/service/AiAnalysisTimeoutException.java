package com.campuscare.ai.service;

import org.springframework.http.HttpStatus;

public class AiAnalysisTimeoutException extends AiAnalysisException {

    public AiAnalysisTimeoutException(String message) {
        super(HttpStatus.GATEWAY_TIMEOUT, "AI_TIMEOUT", message);
    }
}
