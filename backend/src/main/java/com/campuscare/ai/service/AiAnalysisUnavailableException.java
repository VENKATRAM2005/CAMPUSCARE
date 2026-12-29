package com.campuscare.ai.service;

import org.springframework.http.HttpStatus;

public class AiAnalysisUnavailableException extends AiAnalysisException {

    public AiAnalysisUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE", message);
    }
}
