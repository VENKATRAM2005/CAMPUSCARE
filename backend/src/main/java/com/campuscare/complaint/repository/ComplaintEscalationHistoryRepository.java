package com.campuscare.complaint.repository;

import com.campuscare.complaint.entity.ComplaintEscalationHistory;
import com.campuscare.complaint.entity.EscalationLevel;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplaintEscalationHistoryRepository
        extends JpaRepository<ComplaintEscalationHistory, Long> {

    List<ComplaintEscalationHistory> findByComplaint_IdOrderByEscalatedAtAsc(Long complaintId);

    List<ComplaintEscalationHistory> findByEscalatedByAndPreviousLevelOrderByEscalatedAtDesc(
            String escalatedBy, EscalationLevel previousLevel);

    boolean existsByComplaint_IdAndEscalatedByAndPreviousLevel(
            Long complaintId, String escalatedBy, EscalationLevel previousLevel);
}
