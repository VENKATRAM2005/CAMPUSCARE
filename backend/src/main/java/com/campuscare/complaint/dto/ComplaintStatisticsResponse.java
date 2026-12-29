package com.campuscare.complaint.dto;

import java.util.Map;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ComplaintStatisticsResponse {
    private long total;
    private long pending;
    private long inProgress;
    private long resolved;
    private Map<String, Long> categories;
    private Map<String, Long> priorities;
    private Map<String, Long> sentiments;
}
