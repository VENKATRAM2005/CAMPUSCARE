package com.campuscare.ai.entity;

import com.campuscare.complaint.entity.ComplaintCategory;
import com.campuscare.complaint.entity.ComplaintPriority;
import com.campuscare.complaint.entity.ComplaintSentiment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "complaint_ai_suggestions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintAiSuggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "requested_by_login_id", nullable = false, length = 100)
    private String requestedByLoginId;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "suggested_category", nullable = false, length = 40)
    private ComplaintCategory suggestedCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "suggested_priority", nullable = false, length = 20)
    private ComplaintPriority suggestedPriority;

    @Column(name = "suggested_department", nullable = false, length = 100)
    private String suggestedDepartment;

    @Column(nullable = false, length = 300)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ComplaintSentiment sentiment;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
