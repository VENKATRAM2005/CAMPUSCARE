package com.campuscare.ai.service;

import org.springframework.http.HttpStatus;

public class AiAnalysisException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public AiAnalysisException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
