package com.campuscare.ai.dto;

import com.campuscare.complaint.entity.ComplaintCategory;
import com.campuscare.complaint.entity.ComplaintPriority;
import com.campuscare.complaint.entity.ComplaintSentiment;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ComplaintAnalysisResponse {

    private Long analysisId;

    private ComplaintCategory suggestedCategory;

    private ComplaintPriority suggestedPriority;

    private String suggestedDepartment;

    private String summary;

    @JsonIgnore
    private ComplaintSentiment sentiment;

    private LocalDateTime createdAt;
}
