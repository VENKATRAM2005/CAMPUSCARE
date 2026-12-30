package com.campuscare.auth;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campuscare.complaint.repository.ComplaintEscalationHistoryRepository;
import com.campuscare.complaint.repository.ComplaintRepository;
import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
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
class AdminUserManagementIntegrationTest {

    private static final String ADMIN_PASS = "AdminMgmt@123";
    private static final String STAFF_PASS = "StaffMgmt@123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ComplaintRepository complaintRepository;

    @Autowired
    private ComplaintEscalationHistoryRepository escalationHistoryRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        escalationHistoryRepository.deleteAll();
        complaintRepository.deleteAll();

        ensureReadyUser("UM-ADMIN-001", "UM Admin", "um.admin@example.test",
                Role.ADMIN, "ADMINISTRATION", null, ADMIN_PASS);
        ensureReadyUser("UM-MENTOR-001", "UM Mentor", "um.mentor@example.test",
                Role.MENTOR, "CSE", null, STAFF_PASS);
        ensureReadyUser("UM-HOD-001", "UM HOD", "um.hod@example.test",
                Role.HOD, "CSE", null, STAFF_PASS);

        adminToken = loginAndGetToken("UM-ADMIN-001", ADMIN_PASS);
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
            Integer year,
            String rawPassword) {
        User user = userRepository.findByLoginId(loginId).orElseGet(() -> User.builder()
                .loginId(loginId)
                .name(name)
                .email(email)
                .role(role)
                .department(department)
                .year(year)
                .build());
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setFirstLogin(false);
        user.setEnabled(true);
        userRepository.save(user);
    }

    private String loginAndGetToken(String loginId, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", loginId,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private Map<String, Object> registerPayload(
            String loginId,
            String name,
            String email,
            String password,
            Role role,
            String department,
            Integer year) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("loginId", loginId);
        payload.put("name", name);
        payload.put("email", email);
        payload.put("password", password);
        payload.put("role", role.name());
        if (department != null) {
            payload.put("department", department);
        }
        if (year != null) {
            payload.put("year", year);
        }
        return payload;
    }

    @Test
    void adminCanCreateStudentMentorAndHod_andFirstLoginIsEnforced() throws Exception {
        String tempStudentPass = "TmpStu@2026";
        String tempMentorPass = "TmpMen@2026";
        String tempHodPass = "TmpHod@2026";

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-NEW-STU-1", "New Student", "um.new.stu1@example.test",
                                tempStudentPass, Role.STUDENT, "ECE", 3))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-NEW-MEN-1", "New Mentor", "um.new.men1@example.test",
                                tempMentorPass, Role.MENTOR, "MAINTENANCE", null))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-NEW-HOD-1", "New HOD", "um.new.hod1@example.test",
                                tempHodPass, Role.HOD, "ECE", null))))
                .andExpect(status().isCreated());

        // Verify stored accounts enforce firstLogin, enabled, and BCrypt hashing
        User student = userRepository.findByLoginId("UM-NEW-STU-1").orElseThrow();
        assertTrue(student.getFirstLogin());
        assertTrue(student.getEnabled());
        assertEquals(Role.STUDENT, student.getRole());
        assertEquals("ECE", student.getDepartment());
        assertEquals(3, student.getYear());
        assertTrue(passwordEncoder.matches(tempStudentPass, student.getPassword()));
        assertFalse(tempStudentPass.equals(student.getPassword()));

        // Verify Admin lookup endpoint returns expected metadata
        mockMvc.perform(get("/api/auth/user/UM-NEW-STU-1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("New Student")))
                .andExpect(jsonPath("$.role", is("STUDENT")))
                .andExpect(jsonPath("$.department", is("ECE")))
                .andExpect(jsonPath("$.year", is(3)));

        mockMvc.perform(get("/api/auth/user/UM-NEW-MEN-1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role", is("MENTOR")))
                .andExpect(jsonPath("$.department", is("MAINTENANCE")))
                .andExpect(jsonPath("$.year", nullValue()));

        // Verify first-login enforcement for all three newly created accounts
        for (String[] pair : new String[][] {
                {"UM-NEW-STU-1", tempStudentPass, "PermStu@2026"},
                {"UM-NEW-MEN-1", tempMentorPass, "PermMen@2026"},
                {"UM-NEW-HOD-1", tempHodPass, "PermHod@2026"}
        }) {
            MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "loginId", pair[0],
                                    "password", pair[1]))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.firstLogin", is(true)))
                    .andReturn();
            JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
            String token = loginJson.get("token").asText();

            mockMvc.perform(get("/api/complaints")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code", is("PASSWORD_CHANGE_REQUIRED")));

            mockMvc.perform(put("/api/auth/change-password")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "oldPassword", pair[1],
                                    "newPassword", pair[2]))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.firstLogin", is(false)));

            mockMvc.perform(get("/api/complaints")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
        }

        // Verify newly created student can file a complaint routed to their department
        String studentToken = loginAndGetToken("UM-NEW-STU-1", "PermStu@2026");
        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Lab timetable conflict",
                                "description", "DSP lab overlaps with elective seminar on Tuesday.",
                                "category", "ACADEMICS",
                                "priority", "MEDIUM"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.department", is("ECE")))
                .andExpect(jsonPath("$.escalationLevel", is("MENTOR")));
    }

    @Test
    void nonAdminRolesCannotRegisterUsers() throws Exception {
        String mentorToken = loginAndGetToken("UM-MENTOR-001", STAFF_PASS);
        String hodToken = loginAndGetToken("UM-HOD-001", STAFF_PASS);

        String payload = objectMapper.writeValueAsString(registerPayload(
                "UM-BLOCKED-1", "Blocked User", "um.blocked1@example.test",
                "ValidPass@123", Role.STUDENT, "CSE", 1));

        for (String token : new String[] {mentorToken, hodToken}) {
            mockMvc.perform(post("/api/auth/register")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code", is("ACCESS_DENIED")));
        }
    }

    @Test
    void duplicateLoginIdAndEmail_includingCaseVariants_return409() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-DUP-001", "Original User", "um.dup@example.test",
                                "ValidPass@123", Role.STUDENT, "CSE", 2))))
                .andExpect(status().isCreated());

        // Case-variant duplicate loginId
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "um-dup-001", "Other User", "um.unique2@example.test",
                                "ValidPass@123", Role.STUDENT, "CSE", 2))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("CONFLICT")))
                .andExpect(jsonPath("$.message", is("loginId already exists")));

        // Case-variant duplicate email
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-UNIQUE-002", "Other User", "UM.DUP@example.test",
                                "ValidPass@123", Role.STUDENT, "CSE", 2))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("CONFLICT")))
                .andExpect(jsonPath("$.message", is("Email already exists")));
    }

    @Test
    void registerValidation_rejectsMissingDepartmentAndInvalidYear() throws Exception {
        // Student missing department
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-VAL-1", "No Dept Student", "um.val1@example.test",
                                "ValidPass@123", Role.STUDENT, "   ", 2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("BAD_REQUEST")));

        // Student missing year
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-VAL-2", "No Year Student", "um.val2@example.test",
                                "ValidPass@123", Role.STUDENT, "CSE", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("BAD_REQUEST")));

        // Student out-of-range year
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-VAL-3", "Bad Year Student", "um.val3@example.test",
                                "ValidPass@123", Role.STUDENT, "CSE", 5))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.year").exists());

        // Mentor with year supplied
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-VAL-4", "Mentor With Year", "um.val4@example.test",
                                "ValidPass@123", Role.MENTOR, "CSE", 2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("BAD_REQUEST")));

        // HOD missing department
        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerPayload(
                                "UM-VAL-5", "HOD No Dept", "um.val5@example.test",
                                "ValidPass@123", Role.HOD, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("BAD_REQUEST")));
    }
}
