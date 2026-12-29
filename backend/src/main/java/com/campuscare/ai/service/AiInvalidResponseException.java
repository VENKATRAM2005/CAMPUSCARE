package com.campuscare.ai.service;

import org.springframework.http.HttpStatus;

public class AiInvalidResponseException extends AiAnalysisException {

    public AiInvalidResponseException(String message) {
        super(HttpStatus.BAD_GATEWAY, "AI_INVALID_RESPONSE", message);
    }
}
