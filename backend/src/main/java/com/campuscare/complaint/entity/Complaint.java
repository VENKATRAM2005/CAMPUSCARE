package com.campuscare.complaint.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Complaint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String studentId;

    private String studentName;

    private String studentDept;

    private String title;

    @Column(length = 2000)
    private String description;

    private String category;

    private String priority;

    private String status;

    private String department;

    @Enumerated(EnumType.STRING)
    @Column(name = "escalation_level")
    private EscalationLevel escalationLevel;

    private Boolean escalatedToAdmin;

    private Boolean escalatedToHOD;

    @Column(length = 2000)
    private String adminRemarks;

    @Column(name = "hod_remarks", length = 2000)
    private String hodRemarks;

    @Column(length = 2000)
    private String mentorRemarks;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> feedback;

    @Column(length = 5000)
    private String imageUrl;

    @Column(name = "ai_analysis_id")
    private Long aiAnalysisId;

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_suggested_category", length = 40)
    private ComplaintCategory aiSuggestedCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_suggested_priority", length = 20)
    private ComplaintPriority aiSuggestedPriority;

    @Column(name = "ai_summary", length = 300)
    private String aiSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "sentiment", length = 20)
    private ComplaintSentiment sentiment;

    @Column(name = "sentiment_analyzed_at")
    private LocalDateTime sentimentAnalyzedAt;

    private String resolvedByRole;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<Map<String, Object>> statusHistory;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
