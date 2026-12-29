package com.campuscare.complaint.dto;

import com.campuscare.complaint.entity.EscalationLevel;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ComplaintEscalationHistoryResponse {

    private Long id;

    private Long complaintId;

    private EscalationLevel previousLevel;

    private EscalationLevel newLevel;

    private String escalatedBy;

    private String reason;

    private LocalDateTime escalatedAt;
}
