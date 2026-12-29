package com.campuscare.ai.controller;

import com.campuscare.ai.dto.ComplaintAnalysisRequest;
import com.campuscare.ai.dto.ComplaintAnalysisResponse;
import com.campuscare.ai.service.ComplaintAnalysisService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class ComplaintAnalysisController {

    private final ComplaintAnalysisService complaintAnalysisService;

    @PostMapping("/analyze")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ComplaintAnalysisResponse> analyze(
            @Valid @RequestBody ComplaintAnalysisRequest request) {
        return ResponseEntity.ok(complaintAnalysisService.analyze(request));
    }
}
