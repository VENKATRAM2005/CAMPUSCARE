package com.campuscare.complaint.repository;

import com.campuscare.complaint.entity.Complaint;
import com.campuscare.complaint.entity.EscalationLevel;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

    List<Complaint> findByStudentIdOrderByCreatedAtDesc(String studentId);

    List<Complaint> findByDepartmentAndEscalationLevelAndCategoryNotOrderByCreatedAtDesc(
            String department,
            EscalationLevel escalationLevel,
            String category);

    List<Complaint> findByDepartmentAndEscalationLevelOrderByCreatedAtDesc(
            String department,
            EscalationLevel escalationLevel);

    List<Complaint> findAllByOrderByCreatedAtDesc();

    List<Complaint> findByEscalationLevelIsNullOrStatus(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select complaint from Complaint complaint where complaint.id = :id")
    Optional<Complaint> findByIdForUpdate(@Param("id") Long id);

    @Query("select complaint.status as value, count(complaint) as amount from Complaint complaint "
            + "where (:role = 'ADMIN' or (:role = 'STUDENT' and complaint.studentId = :loginId) "
            + "or (:role = 'MENTOR' and ((complaint.department = :department and "
            + "complaint.escalationLevel = com.campuscare.complaint.entity.EscalationLevel.MENTOR and "
            + "complaint.category <> 'MENTOR_RELATED') or complaint.id in :previousIds)) "
            + "or (:role = 'HOD' and ((complaint.department = :department and "
            + "complaint.escalationLevel = com.campuscare.complaint.entity.EscalationLevel.HOD) "
            + "or complaint.id in :previousIds))) group by complaint.status")
    List<ComplaintCountProjection> countVisibleByStatus(
            @Param("role") String role, @Param("loginId") String loginId,
            @Param("department") String department, @Param("previousIds") List<Long> previousIds);

    @Query("select complaint.category as value, count(complaint) as amount from Complaint complaint "
            + "where (:role = 'ADMIN' or (:role = 'STUDENT' and complaint.studentId = :loginId) "
            + "or (:role = 'MENTOR' and ((complaint.department = :department and "
            + "complaint.escalationLevel = com.campuscare.complaint.entity.EscalationLevel.MENTOR and "
            + "complaint.category <> 'MENTOR_RELATED') or complaint.id in :previousIds)) "
            + "or (:role = 'HOD' and ((complaint.department = :department and "
            + "complaint.escalationLevel = com.campuscare.complaint.entity.EscalationLevel.HOD) "
            + "or complaint.id in :previousIds))) group by complaint.category")
    List<ComplaintCountProjection> countVisibleByCategory(
            @Param("role") String role, @Param("loginId") String loginId,
            @Param("department") String department, @Param("previousIds") List<Long> previousIds);

    @Query("select complaint.priority as value, count(complaint) as amount from Complaint complaint "
            + "where (:role = 'ADMIN' or (:role = 'STUDENT' and complaint.studentId = :loginId) "
            + "or (:role = 'MENTOR' and ((complaint.department = :department and "
            + "complaint.escalationLevel = com.campuscare.complaint.entity.EscalationLevel.MENTOR and "
            + "complaint.category <> 'MENTOR_RELATED') or complaint.id in :previousIds)) "
            + "or (:role = 'HOD' and ((complaint.department = :department and "
            + "complaint.escalationLevel = com.campuscare.complaint.entity.EscalationLevel.HOD) "
            + "or complaint.id in :previousIds))) group by complaint.priority")
    List<ComplaintCountProjection> countVisibleByPriority(
            @Param("role") String role, @Param("loginId") String loginId,
            @Param("department") String department, @Param("previousIds") List<Long> previousIds);

    @Query("select complaint.sentiment as value, count(complaint) as amount from Complaint complaint "
            + "where complaint.sentiment is not null and (:role = 'ADMIN' or (:role = 'MENTOR' and "
            + "((complaint.department = :department and complaint.escalationLevel = "
            + "com.campuscare.complaint.entity.EscalationLevel.MENTOR and complaint.category <> 'MENTOR_RELATED') "
            + "or complaint.id in :previousIds)) or (:role = 'HOD' and ((complaint.department = :department "
            + "and complaint.escalationLevel = com.campuscare.complaint.entity.EscalationLevel.HOD) "
            + "or complaint.id in :previousIds))) group by complaint.sentiment")
    List<ComplaintCountProjection> countVisibleSentiments(
            @Param("role") String role, @Param("department") String department,
            @Param("previousIds") List<Long> previousIds);
}
