package com.campuscare.complaint;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campuscare.complaint.config.ComplaintDataMigrationRunner;
import com.campuscare.complaint.entity.Complaint;
import com.campuscare.complaint.entity.ComplaintCategory;
import com.campuscare.complaint.entity.ComplaintPriority;
import com.campuscare.complaint.entity.ComplaintStatus;
import com.campuscare.complaint.entity.EscalationLevel;
import com.campuscare.complaint.repository.ComplaintRepository;
import com.campuscare.complaint.repository.ComplaintEscalationHistoryRepository;
import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ComplaintSecurityIntegrationTest {

    private static final String TEST_PASS = "TestPass@1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ComplaintRepository complaintRepository;

    @Autowired
    private ComplaintEscalationHistoryRepository escalationHistoryRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ComplaintDataMigrationRunner migrationRunner;

    private String studentAToken;
    private String studentBToken;
    private String eceStudentToken;
    private String cseMentorToken;
    private String cseHodToken;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        escalationHistoryRepository.deleteAll();
        complaintRepository.deleteAll();

        ensureReadyUser("TEST-STUDENT-A", "Test Student A", "TEST-STUDENT-A@example.test", Role.STUDENT, "CSE", 4);
        ensureReadyUser("TEST-STUDENT-B", "Test Student B", "TEST-STUDENT-B@example.test", Role.STUDENT, "CSE", 4);
        ensureReadyUser("ECE001", "ECE Student", "ece001@example.test", Role.STUDENT, "ECE", 3);
        ensureReadyUser("FAC001", "Test Mentor", "fac001@example.test", Role.MENTOR, "CSE", null);
        ensureReadyUser("HOD001", "Test HOD", "hod001@example.test", Role.HOD, "CSE", null);
        ensureReadyUser("ADM001", "Test Admin", "adm001@example.test", Role.ADMIN, "ADMINISTRATION", null);

        studentAToken = loginToken("TEST-STUDENT-A");
        studentBToken = loginToken("TEST-STUDENT-B");
        eceStudentToken = loginToken("ECE001");
        cseMentorToken = loginToken("FAC001");
        cseHodToken = loginToken("HOD001");
        adminToken = loginToken("ADM001");
    }

    @AfterEach
    void tearDown() {
        escalationHistoryRepository.deleteAll();
        complaintRepository.deleteAll();
    }

    private void ensureReadyUser(
            String loginId,
            String name,
            String email,
            Role role,
            String department,
            Integer year) {
        User user = userRepository.findByLoginId(loginId).orElseGet(() -> User.builder()
                .loginId(loginId)
                .name(name)
                .email(email)
                .role(role)
                .department(department)
                .year(year)
                .build());
        user.setPassword(passwordEncoder.encode(TEST_PASS));
        user.setFirstLogin(false);
        user.setEnabled(true);
        userRepository.save(user);
    }

    private String loginToken(String loginId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", loginId,
                                "password", TEST_PASS))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private Long createComplaintAs(String token, ComplaintCategory category, ComplaintPriority priority)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Test " + category.name(),
                                "description", "Detailed description for " + category.name(),
                                "category", category.name(),
                                "priority", priority.name()))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("id").asLong();
    }

    @Test
    void createComplaint_enforcesServerSideRoutingIdentityAndRaggingPriority() throws Exception {
        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Lab scheduling",
                                "description", "Conflict in CSE lab hours",
                                "category", "ACADEMICS",
                                "priority", "LOW"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentId", is("TEST-STUDENT-A")))
                .andExpect(jsonPath("$.studentDept", is("CSE")))
                .andExpect(jsonPath("$.department", is("CSE")))
                .andExpect(jsonPath("$.escalationLevel", is("MENTOR")))
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.priority", is("LOW")))
                .andExpect(jsonPath("$.statusHistory", hasSize(1)));

        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Mentor conduct",
                                "description", "Issue regarding mentor availability",
                                "category", "MENTOR_RELATED"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.department", is("CSE")))
                .andExpect(jsonPath("$.escalationLevel", is("HOD")))
                .andExpect(jsonPath("$.escalatedToHOD", is(true)))
                .andExpect(jsonPath("$.escalatedToAdmin", is(false)))
                .andExpect(jsonPath("$.priority", is("MEDIUM")));

        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Broken fan",
                                "description", "Room 204 ceiling fan broken",
                                "category", "INFRASTRUCTURE"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.department", is("MAINTENANCE")))
                .andExpect(jsonPath("$.escalationLevel", is("ADMIN")))
                .andExpect(jsonPath("$.escalatedToAdmin", is(true)));

        // RAGGING must force HIGH priority even when client requests LOW.
        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Hostel harassment",
                                "description", "Urgent ragging incident reported",
                                "category", "RAGGING",
                                "priority", "LOW"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.department", is("ANTI_RAGGING")))
                .andExpect(jsonPath("$.escalationLevel", is("ADMIN")))
                .andExpect(jsonPath("$.priority", is("HIGH")));

        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "ID card replacement",
                                "description", "Need administrative guidance",
                                "category", "OTHERS"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.department", is("ADMINISTRATION")))
                .andExpect(jsonPath("$.escalationLevel", is("ADMIN")));
    }

    @Test
    void statistics_areScopedToVisibleComplaintsAndHideStudentSentiments() throws Exception {
        createComplaintAs(studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.LOW);
        createComplaintAs(studentAToken, ComplaintCategory.INFRASTRUCTURE, ComplaintPriority.HIGH);
        createComplaintAs(studentBToken, ComplaintCategory.RAGGING, ComplaintPriority.HIGH);
        createComplaintAs(eceStudentToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);

        mockMvc.perform(get("/api/complaints/statistics").header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total", is(2)))
                .andExpect(jsonPath("$.pending", is(2)))
                .andExpect(jsonPath("$.inProgress", is(0)))
                .andExpect(jsonPath("$.resolved", is(0)))
                .andExpect(jsonPath("$.categories.ACADEMICS", is(1)))
                .andExpect(jsonPath("$.categories.INFRASTRUCTURE", is(1)))
                .andExpect(jsonPath("$.sentiments").value(nullValue()));

        mockMvc.perform(get("/api/complaints/statistics").header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total", is(1)))
                .andExpect(jsonPath("$.sentiments").isMap());
        mockMvc.perform(get("/api/complaints/statistics").header("Authorization", "Bearer " + cseHodToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total", is(0)));
        mockMvc.perform(get("/api/complaints/statistics").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total", is(4)))
                .andExpect(jsonPath("$.sentiments").isMap());
    }

    @Test
    void statistics_returnsZeroesForAccountWithoutComplaints() throws Exception {
        mockMvc.perform(get("/api/complaints/statistics").header("Authorization", "Bearer " + eceStudentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total", is(0)))
                .andExpect(jsonPath("$.pending", is(0)))
                .andExpect(jsonPath("$.categories").isEmpty())
                .andExpect(jsonPath("$.priorities").isEmpty())
                .andExpect(jsonPath("$.sentiments").value(nullValue()));
    }

    @Test
    void statistics_includeComplaintsVisibleThroughPriorEscalation() throws Exception {
        Long id = createComplaintAs(studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        mockMvc.perform(post("/api/complaints/" + id + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Needs department review\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/complaints/statistics").header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total", is(1)));
        mockMvc.perform(get("/api/complaints/statistics").header("Authorization", "Bearer " + cseHodToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total", is(1)));
    }

    @Test
    void fullComplaintWorkflow_studentMentorHodAdminResolutionAndFeedback() throws Exception {
        Long id = createComplaintAs(studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        mockMvc.perform(post("/api/complaints/" + id + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Requires HOD review\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.escalationLevel", is("HOD")));
        mockMvc.perform(post("/api/complaints/" + id + "/escalate")
                        .header("Authorization", "Bearer " + cseHodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Requires central review\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.escalationLevel", is("ADMIN")));
        mockMvc.perform(patch("/api/complaints/" + id + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\",\"remarks\":\"Action completed\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status", is("RESOLVED")));
        mockMvc.perform(put("/api/complaints/" + id + "/feedback")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":5,\"comment\":\"Thank you\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.feedback.rating", is(5)))
                .andExpect(jsonPath("$.feedback.comment", is("Thank you")));
    }

    @Test
    void createComplaint_rejectsExtraServerControlledFieldsWith400() throws Exception {
        for (String extraField : List.of(
                "studentId",
                "studentDept",
                "department",
                "status",
                "escalationLevel",
                "escalatedToAdmin",
                "escalatedToHOD")) {
            Object extraValue = extraField.startsWith("escalatedTo") ? Boolean.TRUE : "SPOOFED";
            mockMvc.perform(post("/api/complaints")
                            .header("Authorization", "Bearer " + studentAToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "title", "Spoof attempt",
                                    "description", "Testing strict JSON rejection",
                                    "category", "ACADEMICS",
                                    extraField, extraValue))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status", is(400)))
                    .andExpect(jsonPath("$.code", is("UNRECOGNIZED_FIELD")));
        }

        assertEquals(0L, complaintRepository.count());
    }

    @Test
    void visibilityRules_enforcedAcrossAllFourRoles() throws Exception {
        Long cseAcademicsId = createComplaintAs(studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        Long cseMentorRelId = createComplaintAs(studentAToken, ComplaintCategory.MENTOR_RELATED, ComplaintPriority.MEDIUM);
        Long infraId = createComplaintAs(studentAToken, ComplaintCategory.INFRASTRUCTURE, ComplaintPriority.LOW);
        Long raggingId = createComplaintAs(studentBToken, ComplaintCategory.RAGGING, ComplaintPriority.LOW);
        Long eceAcademicsId = createComplaintAs(eceStudentToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);

        // Student A sees only Student A's 3 complaints; forbidden on Student B's complaint.
        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        mockMvc.perform(get("/api/complaints/" + raggingId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isForbidden());

        // CSE Mentor sees only CSE ACADEMICS (MENTOR level); forbidden on MENTOR_RELATED, ADMIN-level, and ECE.
        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(cseAcademicsId.intValue())));

        mockMvc.perform(get("/api/complaints/" + cseMentorRelId)
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/complaints/" + infraId)
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/complaints/" + eceAcademicsId)
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isForbidden());

        // CSE HOD sees only CSE MENTOR_RELATED (HOD level).
        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + cseHodToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(cseMentorRelId.intValue())));

        mockMvc.perform(get("/api/complaints/" + cseAcademicsId)
                        .header("Authorization", "Bearer " + cseHodToken))
                .andExpect(status().isForbidden());

        // ADMIN sees all 5 complaints institution-wide.
        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));
    }

    @Test
    void statusTransitionsAndRoleRestrictions_enforcedStrictly() throws Exception {
        Long cseAcademicsId = createComplaintAs(studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        Long cseMentorRelId = createComplaintAs(studentAToken, ComplaintCategory.MENTOR_RELATED, ComplaintPriority.MEDIUM);
        Long raggingId = createComplaintAs(studentAToken, ComplaintCategory.RAGGING, ComplaintPriority.LOW);

        // Non-student cannot create complaint; student cannot update status.
        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Mentor create",
                                "description", "Should fail",
                                "category", "ACADEMICS"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/complaints/" + cseAcademicsId + "/status")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED"))))
                .andExpect(status().isForbidden());

        // Decision 2: ADMIN cannot directly modify MENTOR-level or HOD-level complaints before escalation.
        mockMvc.perform(patch("/api/complaints/" + cseAcademicsId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "IN_PROGRESS",
                                "remarks", "Admin bypass"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/complaints/" + cseMentorRelId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED"))))
                .andExpect(status().isForbidden());

        // Mentor cannot update HOD-level complaint; HOD cannot update MENTOR-level complaint.
        mockMvc.perform(patch("/api/complaints/" + cseMentorRelId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "IN_PROGRESS"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/complaints/" + cseAcademicsId + "/status")
                        .header("Authorization", "Bearer " + cseHodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "IN_PROGRESS"))))
                .andExpect(status().isForbidden());

        // Mentor updates MENTOR-level complaint: PENDING -> IN_PROGRESS -> RESOLVED.
        mockMvc.perform(patch("/api/complaints/" + cseAcademicsId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "IN_PROGRESS",
                                "remarks", "Investigating lab schedule"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("IN_PROGRESS")))
                .andExpect(jsonPath("$.mentorRemarks", is("Investigating lab schedule")))
                .andExpect(jsonPath("$.statusHistory", hasSize(2)));

        // Cannot revert IN_PROGRESS -> PENDING.
        mockMvc.perform(patch("/api/complaints/" + cseAcademicsId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "PENDING"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/complaints/" + cseAcademicsId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED",
                                "remarks", "Schedule adjusted"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("RESOLVED")))
                .andExpect(jsonPath("$.resolvedByRole", is("MENTOR")))
                .andExpect(jsonPath("$.statusHistory", hasSize(3)));

        // RESOLVED is terminal.
        mockMvc.perform(patch("/api/complaints/" + cseAcademicsId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "IN_PROGRESS"))))
                .andExpect(status().isBadRequest());

        // HOD resolves HOD-level complaint; Admin resolves ADMIN-level complaint.
        mockMvc.perform(patch("/api/complaints/" + cseMentorRelId + "/status")
                        .header("Authorization", "Bearer " + cseHodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED",
                                "remarks", "HOD addressed mentor issue"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hodRemarks", is("HOD addressed mentor issue")))
                .andExpect(jsonPath("$.resolvedByRole", is("HOD")));

        mockMvc.perform(patch("/api/complaints/" + raggingId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED",
                                "remarks", "Disciplinary action completed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adminRemarks", is("Disciplinary action completed")))
                .andExpect(jsonPath("$.resolvedByRole", is("ADMIN")));
    }

    @Test
    void classificationCorrections_reapplyRoutingAndPreserveHistory() throws Exception {
        Long mentorComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.LOW);

        mockMvc.perform(patch("/api/complaints/" + mentorComplaintId + "/classification")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "category", "RAGGING",
                                "priority", "LOW"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category", is("RAGGING")))
                .andExpect(jsonPath("$.priority", is("HIGH")))
                .andExpect(jsonPath("$.department", is("ANTI_RAGGING")))
                .andExpect(jsonPath("$.escalationLevel", is("ADMIN")))
                .andExpect(jsonPath("$.statusHistory", hasSize(2)))
                .andExpect(jsonPath("$.statusHistory[0].status", is("PENDING")))
                .andExpect(jsonPath("$.statusHistory[1].updatedBy", is("MENTOR: Test Mentor")))
                .andExpect(jsonPath("$.statusHistory[1].remarks", org.hamcrest.Matchers.containsString("Classification corrected")));

        Long hodComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.MENTOR_RELATED, ComplaintPriority.MEDIUM);
        mockMvc.perform(patch("/api/complaints/" + hodComplaintId + "/classification")
                        .header("Authorization", "Bearer " + cseHodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("category", "ACADEMICS"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category", is("ACADEMICS")))
                .andExpect(jsonPath("$.priority", is("MEDIUM")))
                .andExpect(jsonPath("$.department", is("CSE")))
                .andExpect(jsonPath("$.escalationLevel", is("MENTOR")));

        Long adminComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.INFRASTRUCTURE, ComplaintPriority.LOW);
        mockMvc.perform(patch("/api/complaints/" + adminComplaintId + "/classification")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "category", "RAGGING", "priority", "LOW"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category", is("RAGGING")))
                .andExpect(jsonPath("$.priority", is("HIGH")))
                .andExpect(jsonPath("$.department", is("ANTI_RAGGING")))
                .andExpect(jsonPath("$.escalationLevel", is("ADMIN")));
    }

    @Test
    void classificationCorrections_enforceRoleLevelAndDepartment() throws Exception {
        Long mentorComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        Long hodComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.MENTOR_RELATED, ComplaintPriority.MEDIUM);
        Long adminComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.INFRASTRUCTURE, ComplaintPriority.MEDIUM);
        Long eceComplaintId = createComplaintAs(
                eceStudentToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);

        String correction = objectMapper.writeValueAsString(Map.of("category", "OTHERS"));
        mockMvc.perform(patch("/api/complaints/" + mentorComplaintId + "/classification")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(correction))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/complaints/" + mentorComplaintId + "/classification")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(correction))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/complaints/" + hodComplaintId + "/classification")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(correction))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/complaints/" + adminComplaintId + "/classification")
                        .header("Authorization", "Bearer " + cseHodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(correction))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/complaints/" + eceComplaintId + "/classification")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(correction))
                .andExpect(status().isForbidden());
    }

    @Test
    void classificationCorrections_validateOnlyCategoryAndPriorityAndRejectResolved() throws Exception {
        Long complaintId = createComplaintAs(
                studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);

        mockMvc.perform(patch("/api/complaints/" + complaintId + "/classification")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"priority\":\"HIGH\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/complaints/" + complaintId + "/classification")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"NO_SUCH_CATEGORY\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/complaints/" + complaintId + "/classification")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ACADEMICS\",\"department\":\"ADMINISTRATION\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("UNRECOGNIZED_FIELD")));

        mockMvc.perform(patch("/api/complaints/" + complaintId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "RESOLVED"))))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/complaints/" + complaintId + "/classification")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("category", "OTHERS"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void escalation_advancesOneLevelAndPreservesComplaintStateAndHistory() throws Exception {
        Long complaintId = createComplaintAs(
                studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);

        mockMvc.perform(post("/api/complaints/" + complaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Department response delayed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.escalationLevel", is("HOD")))
                .andExpect(jsonPath("$.escalatedToHOD", is(true)))
                .andExpect(jsonPath("$.mentorRemarks", nullValue()))
                .andExpect(jsonPath("$.statusHistory", hasSize(1)));

        mockMvc.perform(get("/api/complaints/" + complaintId + "/escalation-history")
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].complaintId", is(complaintId.intValue())))
                .andExpect(jsonPath("$[0].previousLevel", is("MENTOR")))
                .andExpect(jsonPath("$[0].newLevel", is("HOD")))
                .andExpect(jsonPath("$[0].escalatedBy", is("FAC001")))
                .andExpect(jsonPath("$[0].reason", is("Department response delayed")));

        // Previous handlers can still read the complaint and see it in their list.
        mockMvc.perform(get("/api/complaints/" + complaintId)
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(complaintId.intValue())));
        mockMvc.perform(patch("/api/complaints/" + complaintId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "RESOLVED"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/complaints/" + complaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseHodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "HOD review required"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PENDING")))
                .andExpect(jsonPath("$.escalationLevel", is("ADMIN")))
                .andExpect(jsonPath("$.mentorRemarks", nullValue()))
                .andExpect(jsonPath("$.hodRemarks", nullValue()))
                .andExpect(jsonPath("$.statusHistory", hasSize(1)));

        mockMvc.perform(get("/api/complaints/" + complaintId)
                        .header("Authorization", "Bearer " + cseHodToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/complaints/" + complaintId + "/escalation-history")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].previousLevel", is("HOD")))
                .andExpect(jsonPath("$[1].newLevel", is("ADMIN")));

        Long withdrawableId = createComplaintAs(
                studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        mockMvc.perform(post("/api/complaints/" + withdrawableId + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Escalated while pending"))))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/complaints/" + withdrawableId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isNoContent());
        assertEquals(0, escalationHistoryRepository.findByComplaint_IdOrderByEscalatedAtAsc(withdrawableId).size());
    }

    @Test
    void escalation_rejectsUnauthorizedDepartmentsDuplicatesSkippingAndResolvedComplaints() throws Exception {
        Long cseComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        String reason = objectMapper.writeValueAsString(Map.of("reason", "Escalation requested"));

        mockMvc.perform(post("/api/complaints/" + cseComplaintId + "/escalate")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reason))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/complaints/" + cseComplaintId + "/escalate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reason))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/complaints/" + cseComplaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());

        Long eceComplaintId = createComplaintAs(
                eceStudentToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        mockMvc.perform(post("/api/complaints/" + eceComplaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reason))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/complaints/" + cseComplaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reason))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/complaints/" + cseComplaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reason))
                .andExpect(status().isConflict());

        Long resolvedComplaintId = createComplaintAs(
                studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);
        mockMvc.perform(patch("/api/complaints/" + resolvedComplaintId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "RESOLVED"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/complaints/" + resolvedComplaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reason))
                .andExpect(status().isConflict());
    }

    @Test
    void escalationHistory_preservesMentorRelatedPrivacy() throws Exception {
        Long complaintId = createComplaintAs(
                studentAToken, ComplaintCategory.MENTOR_RELATED, ComplaintPriority.MEDIUM);
        mockMvc.perform(post("/api/complaints/" + complaintId + "/escalate")
                        .header("Authorization", "Bearer " + cseHodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "Refer to administration"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.escalationLevel", is("ADMIN")));

        mockMvc.perform(get("/api/complaints/" + complaintId)
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/complaints/" + complaintId + "/escalation-history")
                        .header("Authorization", "Bearer " + cseMentorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/complaints/" + complaintId)
                        .header("Authorization", "Bearer " + cseHodToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/complaints/" + complaintId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void deleteAndFeedback_enforceOwnershipAndStatusRules() throws Exception {
        Long pendingId = createComplaintAs(studentAToken, ComplaintCategory.ACADEMICS, ComplaintPriority.MEDIUM);

        // Feedback rejected while PENDING; rejected for another student.
        mockMvc.perform(put("/api/complaints/" + pendingId + "/feedback")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rating", 5,
                                "comment", "Too early"))))
                .andExpect(status().isBadRequest());

        // Another student cannot delete Student A's PENDING complaint.
        mockMvc.perform(delete("/api/complaints/" + pendingId)
                        .header("Authorization", "Bearer " + studentBToken))
                .andExpect(status().isForbidden());

        // Transition to IN_PROGRESS -> owning student can no longer delete.
        mockMvc.perform(patch("/api/complaints/" + pendingId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "IN_PROGRESS"))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/complaints/" + pendingId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isBadRequest());

        // Resolve -> owning student submits feedback; other student gets 403.
        mockMvc.perform(patch("/api/complaints/" + pendingId + "/status")
                        .header("Authorization", "Bearer " + cseMentorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "RESOLVED"))))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/complaints/" + pendingId + "/feedback")
                        .header("Authorization", "Bearer " + studentBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rating", 4,
                                "comment", "Not owner"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/complaints/" + pendingId + "/feedback")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rating", 5,
                                "comment", "Resolved quickly"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.feedback.rating", is(5)))
                .andExpect(jsonPath("$.feedback.comment", is("Resolved quickly")));

        mockMvc.perform(put("/api/complaints/" + pendingId + "/feedback")
                        .header("Authorization", "Bearer " + studentAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rating", 2,
                                "comment", "Duplicate"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("CONFLICT")));

        // Owning student can delete their own PENDING complaint.
        Long withdrawId = createComplaintAs(studentAToken, ComplaintCategory.INFRASTRUCTURE, ComplaintPriority.LOW);
        mockMvc.perform(delete("/api/complaints/" + withdrawId)
                        .header("Authorization", "Bearer " + studentAToken))
                .andExpect(status().isNoContent());
        assertFalse(complaintRepository.findById(withdrawId).isPresent());
    }

    @Test
    void legacyMigrationRunner_normalizesSafelyAndIdempotently() {
        LocalDateTime now = LocalDateTime.now();
        Complaint legacyInfra = complaintRepository.save(Complaint.builder()
                .studentId("TEST-STUDENT-A")
                .studentName("Test Student A")
                .studentDept("CSE")
                .title("Legacy water filter")
                .description("Original description preserved")
                .category(ComplaintCategory.INFRASTRUCTURE.name())
                .priority(ComplaintPriority.MEDIUM.name())
                .status(ComplaintStatus.PENDING.name())
                .department("MAINTENANCE")
                .escalatedToAdmin(false)
                .escalatedToHOD(false)
                .statusHistory(List.of(Map.of("status", "PENDING", "updatedBy", "System")))
                .createdAt(now)
                .updatedAt(now)
                .build());

        Complaint legacyEscalated = complaintRepository.save(Complaint.builder()
                .studentId("TEST-STUDENT-A")
                .studentName("Test Student A")
                .studentDept("CSE")
                .title("Legacy escalated")
                .description("Escalated status preserved")
                .category(ComplaintCategory.ACADEMICS.name())
                .priority(ComplaintPriority.HIGH.name())
                .status("ESCALATED")
                .department("CSE")
                .escalatedToAdmin(false)
                .escalatedToHOD(true)
                .createdAt(now)
                .updatedAt(now)
                .build());

        migrationRunner.run();
        migrationRunner.run();

        Complaint migratedInfra = complaintRepository.findById(legacyInfra.getId()).orElseThrow();
        assertEquals(EscalationLevel.ADMIN, migratedInfra.getEscalationLevel());
        assertEquals("PENDING", migratedInfra.getStatus());
        assertEquals("MAINTENANCE", migratedInfra.getDepartment());
        assertEquals("Original description preserved", migratedInfra.getDescription());
        assertEquals(1, migratedInfra.getStatusHistory().size());

        Complaint migratedEscalated = complaintRepository.findById(legacyEscalated.getId()).orElseThrow();
        assertEquals(EscalationLevel.HOD, migratedEscalated.getEscalationLevel());
        assertEquals("IN_PROGRESS", migratedEscalated.getStatus());
    }
}
