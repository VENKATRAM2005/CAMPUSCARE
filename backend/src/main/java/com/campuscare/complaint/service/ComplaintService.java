package com.campuscare.complaint.service;

import com.campuscare.complaint.dto.ComplaintCreateRequest;
import com.campuscare.complaint.dto.ComplaintClassificationUpdateRequest;
import com.campuscare.ai.dto.ComplaintAnalysisResponse;
import com.campuscare.ai.service.AiAnalysisException;
import com.campuscare.ai.service.ComplaintAnalysisService;
import com.campuscare.complaint.dto.ComplaintEscalationHistoryResponse;
import com.campuscare.complaint.dto.ComplaintEscalationRequest;
import com.campuscare.complaint.dto.ComplaintFeedbackRequest;
import com.campuscare.complaint.dto.ComplaintResponse;
import com.campuscare.complaint.dto.ComplaintStatisticsResponse;
import com.campuscare.complaint.dto.ComplaintStatusUpdateRequest;
import com.campuscare.complaint.entity.Complaint;
import com.campuscare.complaint.entity.ComplaintEscalationHistory;
import com.campuscare.complaint.entity.ComplaintCategory;
import com.campuscare.complaint.entity.ComplaintPriority;
import com.campuscare.complaint.entity.ComplaintStatus;
import com.campuscare.complaint.entity.EscalationLevel;
import com.campuscare.complaint.repository.ComplaintRepository;
import com.campuscare.complaint.repository.ComplaintCountProjection;
import com.campuscare.complaint.repository.ComplaintEscalationHistoryRepository;
import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.exception.BadRequestException;
import com.campuscare.exception.ConflictException;
import com.campuscare.exception.ResourceNotFoundException;
import com.campuscare.exception.UnauthorizedException;
import com.campuscare.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ComplaintService {

    private static final String DEPT_MAINTENANCE = "MAINTENANCE";
    private static final String DEPT_ANTI_RAGGING = "ANTI_RAGGING";
    private static final String DEPT_ADMINISTRATION = "ADMINISTRATION";

    private final ComplaintRepository complaintRepository;
    private final ComplaintEscalationHistoryRepository escalationHistoryRepository;
    private final ComplaintAnalysisService complaintAnalysisService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<ComplaintResponse> getComplaints() {
        User caller = resolveAuthenticatedUser();

        List<Complaint> complaints = switch (caller.getRole()) {
            case STUDENT -> complaintRepository.findByStudentIdOrderByCreatedAtDesc(caller.getLoginId());
            case MENTOR -> complaintRepository
                    .findByDepartmentAndEscalationLevelAndCategoryNotOrderByCreatedAtDesc(
                            caller.getDepartment(),
                            EscalationLevel.MENTOR,
                            ComplaintCategory.MENTOR_RELATED.name());
            case HOD -> complaintRepository.findByDepartmentAndEscalationLevelOrderByCreatedAtDesc(
                    caller.getDepartment(),
                    EscalationLevel.HOD);
            case ADMIN -> complaintRepository.findAllByOrderByCreatedAtDesc();
        };

        return includePreviouslyEscalatedComplaints(caller, complaints).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ComplaintResponse getComplaintById(Long id) {
        User caller = resolveAuthenticatedUser();
        Complaint complaint = findComplaintOrThrow(id);

        if (!canViewComplaint(caller, complaint)) {
            throw new AccessDeniedException("You do not have permission to view this complaint");
        }

        return toResponse(complaint);
    }

    @Transactional(readOnly = true)
    public ComplaintStatisticsResponse getComplaintStatistics() {
        User caller = resolveAuthenticatedUser();
        List<Long> previousIds = List.of(-1L);
        if (caller.getRole() == Role.MENTOR || caller.getRole() == Role.HOD) {
            EscalationLevel level = escalationLevelFor(caller.getRole());
            previousIds = escalationHistoryRepository
                    .findByEscalatedByAndPreviousLevelOrderByEscalatedAtDesc(caller.getLoginId(), level)
                    .stream()
                    .map(ComplaintEscalationHistory::getComplaint)
                    .filter(complaint -> caller.getRole() != Role.MENTOR
                            || !ComplaintCategory.MENTOR_RELATED.name().equals(complaint.getCategory()))
                    .map(Complaint::getId)
                    .distinct()
                    .toList();
            if (previousIds.isEmpty()) previousIds = List.of(-1L);
        }
        String role = caller.getRole().name();
        String department = caller.getDepartment() == null ? "" : caller.getDepartment();
        var statuses = complaintRepository.countVisibleByStatus(role, caller.getLoginId(), department, previousIds);
        long pending = countStatus(statuses, ComplaintStatus.PENDING.name());
        long inProgress = countStatus(statuses, ComplaintStatus.IN_PROGRESS.name())
                + countStatus(statuses, "ESCALATED");
        long resolved = countStatus(statuses, ComplaintStatus.RESOLVED.name());
        Map<String, Long> sentiments = caller.getRole() == Role.STUDENT ? null
                : toCountMap(complaintRepository.countVisibleSentiments(role, department, previousIds));
        return ComplaintStatisticsResponse.builder()
                .total(statuses.stream().mapToLong(ComplaintCountProjection::getAmount).sum())
                .pending(pending)
                .inProgress(inProgress)
                .resolved(resolved)
                .categories(toCountMap(complaintRepository.countVisibleByCategory(
                        role, caller.getLoginId(), department, previousIds)))
                .priorities(toCountMap(complaintRepository.countVisibleByPriority(
                        role, caller.getLoginId(), department, previousIds)))
                .sentiments(sentiments)
                .build();
    }

    private long countStatus(List<ComplaintCountProjection> counts, String status) {
        return counts.stream().filter(row -> status.equals(row.getValue()))
                .mapToLong(ComplaintCountProjection::getAmount).sum();
    }

    private Map<String, Long> toCountMap(List<ComplaintCountProjection> rows) {
        return rows.stream().collect(Collectors.toMap(
                ComplaintCountProjection::getValue, ComplaintCountProjection::getAmount, Long::sum,
                LinkedHashMap::new));
    }

    public ComplaintResponse createComplaint(ComplaintCreateRequest request) {
        User caller = resolveAuthenticatedUser();
        if (caller.getRole() != Role.STUDENT) {
            throw new AccessDeniedException("Only students can file complaints");
        }

        String studentDept = caller.getDepartment();
        if (studentDept == null || studentDept.isBlank()) {
            throw new BadRequestException("Student account does not have an assigned department");
        }

        RoutingDecision routing = resolveRouting(request.getCategory(), studentDept.trim());
        ComplaintPriority priority = resolvePriority(request.getCategory(), request.getPriority());
        ComplaintAnalysisResponse aiSuggestion = resolveAiSuggestion(request);
        LocalDateTime now = LocalDateTime.now();

        List<Map<String, Object>> history = new ArrayList<>();
        history.add(buildHistoryEntry(
                ComplaintStatus.PENDING.name(),
                now,
                caller.getName(),
                "Grievance filed successfully."));

        Complaint complaint = Complaint.builder()
                .studentId(caller.getLoginId())
                .studentName(caller.getName())
                .studentDept(studentDept.trim())
                .title(request.getTitle().trim())
                .description(request.getDescription().trim())
                .category(request.getCategory().name())
                .priority(priority.name())
                .status(ComplaintStatus.PENDING.name())
                .department(routing.department())
                .escalationLevel(routing.escalationLevel())
                .escalatedToHOD(routing.escalatedToHOD())
                .escalatedToAdmin(routing.escalatedToAdmin())
                .imageUrl(request.getImageUrl())
                .aiAnalysisId(aiSuggestion != null ? aiSuggestion.getAnalysisId() : null)
                .aiSuggestedCategory(aiSuggestion != null ? aiSuggestion.getSuggestedCategory() : null)
                .aiSuggestedPriority(aiSuggestion != null ? aiSuggestion.getSuggestedPriority() : null)
                .aiSummary(aiSuggestion != null ? aiSuggestion.getSummary() : null)
                .sentiment(aiSuggestion != null ? aiSuggestion.getSentiment() : null)
                .sentimentAnalyzedAt(aiSuggestion != null && aiSuggestion.getSentiment() != null
                        ? aiSuggestion.getCreatedAt() : null)
                .statusHistory(history)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toResponse(complaintRepository.save(complaint));
    }

    private ComplaintAnalysisResponse resolveAiSuggestion(ComplaintCreateRequest request) {
        try {
            return complaintAnalysisService.findReusableAnalysis(
                            request.getAnalysisId(), request.getTitle(), request.getDescription())
                    .orElseGet(() -> complaintAnalysisService.analyze(
                            com.campuscare.ai.dto.ComplaintAnalysisRequest.builder()
                                    .title(request.getTitle())
                                    .description(request.getDescription())
                                    .build()));
        } catch (AiAnalysisException exception) {
            return null;
        }
    }

    @Transactional
    public ComplaintResponse updateComplaintStatus(Long id, ComplaintStatusUpdateRequest request) {
        User caller = resolveAuthenticatedUser();
        Complaint complaint = findComplaintOrThrow(id);

        if (!canModifyComplaintStatus(caller, complaint)) {
            throw new AccessDeniedException("You do not have permission to update this complaint");
        }

        ComplaintStatus currentStatus = parseCurrentStatus(complaint.getStatus());
        ComplaintStatus targetStatus = request.getStatus();
        validateStatusTransition(currentStatus, targetStatus);

        LocalDateTime now = LocalDateTime.now();
        String trimmedRemarks = request.getRemarks() != null && !request.getRemarks().isBlank()
                ? request.getRemarks().trim()
                : null;

        complaint.setStatus(targetStatus.name());
        complaint.setUpdatedAt(now);

        if (trimmedRemarks != null) {
            switch (caller.getRole()) {
                case MENTOR -> complaint.setMentorRemarks(trimmedRemarks);
                case HOD -> complaint.setHodRemarks(trimmedRemarks);
                case ADMIN -> complaint.setAdminRemarks(trimmedRemarks);
                case STUDENT -> throw new AccessDeniedException("Students cannot update complaint status");
            }
        }

        if (targetStatus == ComplaintStatus.RESOLVED) {
            complaint.setResolvedByRole(caller.getRole().name());
        }

        List<Map<String, Object>> history = complaint.getStatusHistory() != null
                ? new ArrayList<>(complaint.getStatusHistory())
                : new ArrayList<>();
        history.add(buildHistoryEntry(
                targetStatus.name(),
                now,
                caller.getRole().name() + ": " + caller.getName(),
                trimmedRemarks));
        complaint.setStatusHistory(history);

        return toResponse(complaintRepository.save(complaint));
    }

    @Transactional
    public ComplaintResponse updateComplaintClassification(
            Long id, ComplaintClassificationUpdateRequest request) {
        User caller = resolveAuthenticatedUser();
        Complaint complaint = findComplaintOrThrow(id);

        if (!canModifyComplaintStatus(caller, complaint)) {
            throw new AccessDeniedException("You do not have permission to correct this complaint classification");
        }
        if (ComplaintStatus.RESOLVED.name().equals(complaint.getStatus())) {
            throw new BadRequestException("Resolved complaints cannot change classification");
        }

        ComplaintCategory previousCategory = ComplaintCategory.valueOf(complaint.getCategory());
        ComplaintPriority previousPriority = ComplaintPriority.valueOf(complaint.getPriority());
        ComplaintCategory correctedCategory = request.getCategory();
        ComplaintPriority correctedPriority = resolvePriority(
                correctedCategory,
                request.getPriority() != null ? request.getPriority() : previousPriority);
        RoutingDecision routing = resolveRouting(correctedCategory, complaint.getStudentDept());

        LocalDateTime now = LocalDateTime.now();
        complaint.setCategory(correctedCategory.name());
        complaint.setPriority(correctedPriority.name());
        complaint.setDepartment(routing.department());
        complaint.setEscalationLevel(routing.escalationLevel());
        complaint.setEscalatedToHOD(routing.escalatedToHOD());
        complaint.setEscalatedToAdmin(routing.escalatedToAdmin());
        complaint.setUpdatedAt(now);

        List<Map<String, Object>> history = complaint.getStatusHistory() != null
                ? new ArrayList<>(complaint.getStatusHistory())
                : new ArrayList<>();
        String correction = "Classification corrected: category " + previousCategory + " -> "
                + correctedCategory + ", priority " + previousPriority + " -> " + correctedPriority;
        history.add(buildHistoryEntry(
                complaint.getStatus(), now, caller.getRole().name() + ": " + caller.getName(), correction));
        complaint.setStatusHistory(history);

        return toResponse(complaintRepository.save(complaint));
    }

    @Transactional
    public ComplaintResponse escalateComplaint(Long id, ComplaintEscalationRequest request) {
        User caller = resolveAuthenticatedUser();
        Complaint complaint = complaintRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));

        if (ComplaintStatus.RESOLVED.name().equals(complaint.getStatus())) {
            throw new ConflictException("Resolved complaints cannot be escalated");
        }

        EscalationLevel previousLevel = resolveEscalationLevel(complaint);
        EscalationLevel callerLevel = escalationLevelFor(caller.getRole());
        if (callerLevel == null) {
            throw new AccessDeniedException("Only current-level staff can escalate complaints");
        }
        if (previousLevel == EscalationLevel.ADMIN) {
            throw new ConflictException("Complaint is already at the highest escalation level");
        }
        if (callerLevel != previousLevel) {
            if (callerLevel.ordinal() > previousLevel.ordinal()) {
                throw new ConflictException("Escalation cannot skip a level");
            }
            throw new ConflictException("Complaint has already moved beyond your escalation level");
        }

        if (caller.getRole() != Role.ADMIN
                && !Objects.equals(complaint.getDepartment(), caller.getDepartment())) {
            throw new AccessDeniedException("You can only escalate complaints in your department");
        }
        if (caller.getRole() == Role.MENTOR
                && ComplaintCategory.MENTOR_RELATED.name().equals(complaint.getCategory())) {
            throw new AccessDeniedException("Mentors cannot access mentor-related complaints");
        }

        EscalationLevel newLevel = previousLevel == EscalationLevel.MENTOR
                ? EscalationLevel.HOD
                : EscalationLevel.ADMIN;
        LocalDateTime now = LocalDateTime.now();
        complaint.setEscalationLevel(newLevel);
        if (newLevel == EscalationLevel.HOD) {
            complaint.setEscalatedToHOD(true);
        } else {
            complaint.setEscalatedToAdmin(true);
        }
        complaint.setUpdatedAt(now);
        Complaint savedComplaint = complaintRepository.save(complaint);

        escalationHistoryRepository.save(ComplaintEscalationHistory.builder()
                .complaint(savedComplaint)
                .previousLevel(previousLevel)
                .newLevel(newLevel)
                .escalatedBy(caller.getLoginId())
                .reason(request.getReason().trim())
                .escalatedAt(now)
                .build());

        return toResponse(savedComplaint);
    }

    @Transactional(readOnly = true)
    public List<ComplaintEscalationHistoryResponse> getComplaintEscalationHistory(Long id) {
        User caller = resolveAuthenticatedUser();
        Complaint complaint = findComplaintOrThrow(id);
        if (!canViewComplaint(caller, complaint)) {
            throw new AccessDeniedException("You do not have permission to view this complaint");
        }

        return escalationHistoryRepository.findByComplaint_IdOrderByEscalatedAtAsc(id).stream()
                .map(this::toEscalationHistoryResponse)
                .toList();
    }

    @Transactional
    public ComplaintResponse submitFeedback(Long id, ComplaintFeedbackRequest request) {
        User caller = resolveAuthenticatedUser();
        Complaint complaint = complaintRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));

        if (caller.getRole() != Role.STUDENT || !Objects.equals(complaint.getStudentId(), caller.getLoginId())) {
            throw new AccessDeniedException("Only the complaint owner can submit feedback");
        }

        if (!ComplaintStatus.RESOLVED.name().equals(complaint.getStatus())) {
            throw new BadRequestException("Feedback can only be submitted on resolved complaints");
        }
        if (complaint.getFeedback() != null) {
            throw new ConflictException("Feedback has already been submitted for this complaint");
        }

        Map<String, Object> feedbackMap = new LinkedHashMap<>();
        feedbackMap.put("rating", request.getRating());
        feedbackMap.put("comment", request.getComment() != null ? request.getComment().trim() : "");

        complaint.setFeedback(feedbackMap);
        complaint.setUpdatedAt(LocalDateTime.now());

        return toResponse(complaintRepository.save(complaint));
    }

    @Transactional
    public void deleteComplaint(Long id) {
        User caller = resolveAuthenticatedUser();
        Complaint complaint = findComplaintOrThrow(id);

        if (caller.getRole() != Role.STUDENT || !Objects.equals(complaint.getStudentId(), caller.getLoginId())) {
            throw new AccessDeniedException("Only the complaint owner can delete this complaint");
        }

        if (!ComplaintStatus.PENDING.name().equals(complaint.getStatus())) {
            throw new BadRequestException("Only pending complaints can be withdrawn");
        }

        complaintRepository.delete(complaint);
    }

    private User resolveAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new UnauthorizedException("Authentication required");
        }

        return userRepository.findByLoginId(authentication.getName())
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }

    private Complaint findComplaintOrThrow(Long id) {
        return complaintRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));
    }

    private boolean canViewComplaint(User caller, Complaint complaint) {
        boolean previousHandler = isPreviousHandler(caller, complaint);
        return switch (caller.getRole()) {
            case ADMIN -> true;
            case STUDENT -> Objects.equals(complaint.getStudentId(), caller.getLoginId());
            case MENTOR -> Objects.equals(complaint.getDepartment(), caller.getDepartment())
                    && resolveEscalationLevel(complaint) == EscalationLevel.MENTOR
                    && !ComplaintCategory.MENTOR_RELATED.name().equals(complaint.getCategory())
                    || previousHandler
                    && !ComplaintCategory.MENTOR_RELATED.name().equals(complaint.getCategory());
            case HOD -> Objects.equals(complaint.getDepartment(), caller.getDepartment())
                    && resolveEscalationLevel(complaint) == EscalationLevel.HOD
                    || previousHandler;
        };
    }

    private List<Complaint> includePreviouslyEscalatedComplaints(User caller, List<Complaint> currentComplaints) {
        EscalationLevel callerLevel = escalationLevelFor(caller.getRole());
        if (callerLevel == null || caller.getRole() == Role.ADMIN) {
            return currentComplaints;
        }

        Map<Long, Complaint> visible = new LinkedHashMap<>();
        currentComplaints.forEach(complaint -> visible.put(complaint.getId(), complaint));
        escalationHistoryRepository
                .findByEscalatedByAndPreviousLevelOrderByEscalatedAtDesc(caller.getLoginId(), callerLevel)
                .stream()
                .map(ComplaintEscalationHistory::getComplaint)
                .filter(complaint -> caller.getRole() != Role.MENTOR
                        || !ComplaintCategory.MENTOR_RELATED.name().equals(complaint.getCategory()))
                .forEach(complaint -> visible.putIfAbsent(complaint.getId(), complaint));
        return new ArrayList<>(visible.values());
    }

    private boolean isPreviousHandler(User caller, Complaint complaint) {
        EscalationLevel callerLevel = escalationLevelFor(caller.getRole());
        if (callerLevel == null) {
            return false;
        }
        if (caller.getRole() == Role.MENTOR
                && ComplaintCategory.MENTOR_RELATED.name().equals(complaint.getCategory())) {
            return false;
        }
        return escalationHistoryRepository.existsByComplaint_IdAndEscalatedByAndPreviousLevel(
                complaint.getId(), caller.getLoginId(), callerLevel);
    }

    private EscalationLevel escalationLevelFor(Role role) {
        return switch (role) {
            case MENTOR -> EscalationLevel.MENTOR;
            case HOD -> EscalationLevel.HOD;
            case ADMIN -> EscalationLevel.ADMIN;
            case STUDENT -> null;
        };
    }

    private ComplaintEscalationHistoryResponse toEscalationHistoryResponse(ComplaintEscalationHistory history) {
        return ComplaintEscalationHistoryResponse.builder()
                .id(history.getId())
                .complaintId(history.getComplaint().getId())
                .previousLevel(history.getPreviousLevel())
                .newLevel(history.getNewLevel())
                .escalatedBy(history.getEscalatedBy())
                .reason(history.getReason())
                .escalatedAt(history.getEscalatedAt())
                .build();
    }

    private boolean canModifyComplaintStatus(User caller, Complaint complaint) {
        EscalationLevel level = resolveEscalationLevel(complaint);
        return switch (caller.getRole()) {
            case STUDENT -> false;
            case MENTOR -> Objects.equals(complaint.getDepartment(), caller.getDepartment())
                    && level == EscalationLevel.MENTOR
                    && !ComplaintCategory.MENTOR_RELATED.name().equals(complaint.getCategory());
            case HOD -> Objects.equals(complaint.getDepartment(), caller.getDepartment())
                    && level == EscalationLevel.HOD;
            case ADMIN -> level == EscalationLevel.ADMIN;
        };
    }

    private EscalationLevel resolveEscalationLevel(Complaint complaint) {
        if (complaint.getEscalationLevel() != null) {
            return complaint.getEscalationLevel();
        }
        return inferEscalationLevel(complaint);
    }

    public static EscalationLevel inferEscalationLevel(Complaint complaint) {
        if (Boolean.TRUE.equals(complaint.getEscalatedToAdmin())) {
            return EscalationLevel.ADMIN;
        }
        String category = complaint.getCategory();
        if (ComplaintCategory.INFRASTRUCTURE.name().equals(category)
                || ComplaintCategory.RAGGING.name().equals(category)
                || ComplaintCategory.OTHERS.name().equals(category)) {
            return EscalationLevel.ADMIN;
        }
        if (Boolean.TRUE.equals(complaint.getEscalatedToHOD())
                || ComplaintCategory.MENTOR_RELATED.name().equals(category)) {
            return EscalationLevel.HOD;
        }
        return EscalationLevel.MENTOR;
    }

    private static RoutingDecision resolveRouting(ComplaintCategory category, String studentDept) {
        return switch (category) {
            case ACADEMICS -> new RoutingDecision(studentDept, EscalationLevel.MENTOR, false, false);
            case MENTOR_RELATED -> new RoutingDecision(studentDept, EscalationLevel.HOD, true, false);
            case INFRASTRUCTURE -> new RoutingDecision(DEPT_MAINTENANCE, EscalationLevel.ADMIN, false, true);
            case RAGGING -> new RoutingDecision(DEPT_ANTI_RAGGING, EscalationLevel.ADMIN, false, true);
            case OTHERS -> new RoutingDecision(DEPT_ADMINISTRATION, EscalationLevel.ADMIN, false, true);
        };
    }

    public static String resolveDepartment(ComplaintCategory category, String studentDept) {
        if (studentDept == null || studentDept.isBlank()) {
            throw new BadRequestException("Student account does not have an assigned department");
        }
        return resolveRouting(category, studentDept.trim()).department();
    }

    private ComplaintPriority resolvePriority(ComplaintCategory category, ComplaintPriority requestedPriority) {
        if (category == ComplaintCategory.RAGGING) {
            return ComplaintPriority.HIGH;
        }
        return requestedPriority != null ? requestedPriority : ComplaintPriority.MEDIUM;
    }

    private ComplaintStatus parseCurrentStatus(String rawStatus) {
        if ("ESCALATED".equalsIgnoreCase(rawStatus)) {
            return ComplaintStatus.IN_PROGRESS;
        }
        try {
            return ComplaintStatus.valueOf(rawStatus);
        } catch (Exception ex) {
            throw new BadRequestException("Unsupported complaint status: " + rawStatus);
        }
    }

    private void validateStatusTransition(ComplaintStatus current, ComplaintStatus target) {
        if (current == ComplaintStatus.RESOLVED) {
            throw new BadRequestException("Resolved complaints cannot change status");
        }
        if (current == ComplaintStatus.IN_PROGRESS && target == ComplaintStatus.PENDING) {
            throw new BadRequestException("Cannot revert complaint from IN_PROGRESS to PENDING");
        }
    }

    private Map<String, Object> buildHistoryEntry(
            String status,
            LocalDateTime timestamp,
            String updatedBy,
            String remarks) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("status", status);
        entry.put("timestamp", timestamp.toString());
        entry.put("updatedBy", updatedBy);
        if (remarks != null) {
            entry.put("remarks", remarks);
        }
        return entry;
    }

    private ComplaintResponse toResponse(Complaint complaint) {
        String status = "ESCALATED".equalsIgnoreCase(complaint.getStatus())
                ? ComplaintStatus.IN_PROGRESS.name()
                : complaint.getStatus();

        return ComplaintResponse.builder()
                .id(complaint.getId())
                .studentId(complaint.getStudentId())
                .studentName(complaint.getStudentName())
                .studentDept(complaint.getStudentDept())
                .title(complaint.getTitle())
                .description(complaint.getDescription())
                .category(complaint.getCategory())
                .priority(complaint.getPriority())
                .status(status)
                .department(complaint.getDepartment())
                .escalationLevel(resolveEscalationLevel(complaint))
                .escalatedToAdmin(complaint.getEscalatedToAdmin())
                .escalatedToHOD(complaint.getEscalatedToHOD())
                .adminRemarks(complaint.getAdminRemarks())
                .hodRemarks(complaint.getHodRemarks())
                .mentorRemarks(complaint.getMentorRemarks())
                .feedback(complaint.getFeedback())
                .imageUrl(complaint.getImageUrl())
                .aiAnalysisId(complaint.getAiAnalysisId())
                .aiSuggestedCategory(complaint.getAiSuggestedCategory())
                .aiSuggestedPriority(complaint.getAiSuggestedPriority())
                .aiSummary(complaint.getAiSummary())
                .sentiment(isAuthorizedStaff() ? complaint.getSentiment() : null)
                .sentimentAnalyzedAt(isAuthorizedStaff() ? complaint.getSentimentAnalyzedAt() : null)
                .resolvedByRole(complaint.getResolvedByRole())
                .statusHistory(complaint.getStatusHistory())
                .createdAt(complaint.getCreatedAt())
                .updatedAt(complaint.getUpdatedAt())
                .build();
    }

    private boolean isAuthorizedStaff() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && (authentication.getAuthorities().stream().anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_MENTOR")
                                || authority.getAuthority().equals("ROLE_HOD")
                                || authority.getAuthority().equals("ROLE_ADMIN")));
    }

    private record RoutingDecision(
            String department,
            EscalationLevel escalationLevel,
            boolean escalatedToHOD,
            boolean escalatedToAdmin) {
    }
}
