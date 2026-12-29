package com.campuscare.ai;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campuscare.ai.repository.ComplaintAiSuggestionRepository;
import com.campuscare.ai.service.AiAnalysisTimeoutException;
import com.campuscare.ai.service.ComplaintAnalysisService;
import com.campuscare.ai.service.GeminiAnalysisClient;
import com.campuscare.complaint.repository.ComplaintRepository;
import com.campuscare.complaint.repository.ComplaintEscalationHistoryRepository;
import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.complaint.entity.ComplaintSentiment;
import com.campuscare.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ComplaintAnalysisIntegrationTest {

    private static final String TEST_PASSWORD = "AnalysisTest@1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ComplaintAiSuggestionRepository suggestionRepository;

    @Autowired
    private ComplaintRepository complaintRepository;

    @Autowired
    private ComplaintEscalationHistoryRepository escalationHistoryRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ComplaintAnalysisService complaintAnalysisService;

    @MockitoBean
    private GeminiAnalysisClient geminiAnalysisClient;

    private String studentToken;
    private String secondStudentToken;
    private String hodToken;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        suggestionRepository.deleteAll();
        escalationHistoryRepository.deleteAll();
        complaintRepository.deleteAll();
        makeReady("TEST-STUDENT-C", Role.STUDENT, "CSE");
        makeReady("TEST-STUDENT-B", Role.STUDENT, "CSE");
        makeReady("HOD001", Role.HOD, "CSE");
        makeReady("ADMIN001", Role.ADMIN, "ADMINISTRATION");
        studentToken = login("TEST-STUDENT-C");
        secondStudentToken = login("TEST-STUDENT-B");
        hodToken = login("HOD001");
        adminToken = login("ADMIN001");
        reset(geminiAnalysisClient);
        ReflectionTestUtils.setField(complaintAnalysisService, "apiKey", "test-only-gemini-key");
    }

    private void makeReady(String loginId, Role role, String department) {
        User user = userRepository.findByLoginId(loginId).orElseGet(() -> User.builder()
                .loginId(loginId)
                .name(loginId)
                .email(loginId.toLowerCase() + "@campuscare.test")
                .role(role)
                .department(department)
                .build());
        user.setPassword(passwordEncoder.encode(TEST_PASSWORD));
        user.setRole(role);
        user.setDepartment(department);
        user.setEnabled(true);
        user.setFirstLogin(false);
        userRepository.save(user);
    }

    private String login(String loginId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", loginId,
                                "password", TEST_PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private String analyzeBody() throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "title", "Classroom projector is broken",
                "description", "The projector in our classroom stopped working during the lecture."));
    }

    @Test
    void analyze_persistsSeparateSuggestionAndUsesServerRouting() throws Exception {
        long complaintCountBefore = complaintRepository.count();
        when(geminiAnalysisClient.analyze(anyString(), anyString())).thenReturn(
                "{\"category\":\"INFRASTRUCTURE\",\"priority\":\"MEDIUM\","
                        + "\"summary\":\"Classroom projector has stopped working.\"}");

        mockMvc.perform(post("/api/ai/analyze")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(analyzeBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestedCategory", is("INFRASTRUCTURE")))
                .andExpect(jsonPath("$.suggestedPriority", is("MEDIUM")))
                .andExpect(jsonPath("$.suggestedDepartment", is("MAINTENANCE")))
                .andExpect(jsonPath("$.summary", is("Classroom projector has stopped working.")));

        org.junit.jupiter.api.Assertions.assertEquals(1, suggestionRepository.count());
        org.junit.jupiter.api.Assertions.assertEquals(complaintCountBefore, complaintRepository.count());
        verify(geminiAnalysisClient).analyze(
                "Classroom projector is broken",
                "The projector in our classroom stopped working during the lecture.");
    }

    @Test
    void analyze_forcesHighPriorityForRagging() throws Exception {
        when(geminiAnalysisClient.analyze(anyString(), anyString())).thenReturn(
                "{\"category\":\"RAGGING\",\"priority\":\"LOW\",\"summary\":\"Student reports harassment.\"}");

        mockMvc.perform(post("/api/ai/analyze")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(analyzeBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestedCategory", is("RAGGING")))
                .andExpect(jsonPath("$.suggestedPriority", is("HIGH")))
                .andExpect(jsonPath("$.suggestedDepartment", is("ANTI_RAGGING")));
    }

    @Test
    void analyze_rejectsInvalidModelOutputWithoutPersisting() throws Exception {
        when(geminiAnalysisClient.analyze(anyString(), anyString())).thenReturn(
                "{\"category\":\"NOT_A_CATEGORY\",\"priority\":\"URGENT\",\"summary\":\"Invalid\"}");

        mockMvc.perform(post("/api/ai/analyze")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(analyzeBody()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code", is("AI_INVALID_RESPONSE")));

        org.junit.jupiter.api.Assertions.assertEquals(0, suggestionRepository.count());
    }

    @Test
    void analyze_handlesModelTimeoutWithoutPersisting() throws Exception {
        when(geminiAnalysisClient.analyze(anyString(), anyString()))
                .thenThrow(new AiAnalysisTimeoutException("Test timeout"));

        mockMvc.perform(post("/api/ai/analyze")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(analyzeBody()))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code", is("AI_TIMEOUT")));

        org.junit.jupiter.api.Assertions.assertEquals(0, suggestionRepository.count());
    }

    @Test
    void analyze_handlesMissingApiKeyWithoutCallingModel() throws Exception {
        ReflectionTestUtils.setField(complaintAnalysisService, "apiKey", " ");
        try {
            mockMvc.perform(post("/api/ai/analyze")
                            .header("Authorization", "Bearer " + studentToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(analyzeBody()))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code", is("AI_UNAVAILABLE")));
            verifyNoInteractions(geminiAnalysisClient);
        } finally {
            ReflectionTestUtils.setField(complaintAnalysisService, "apiKey", "test-only-gemini-key");
        }
    }

    @Test
    void analyze_requiresAuthenticationAndStudentRole() throws Exception {
        mockMvc.perform(post("/api/ai/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(analyzeBody()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/ai/analyze")
                        .header("Authorization", "Bearer " + hodToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(analyzeBody()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(geminiAnalysisClient);
    }

    @Test
    void createComplaint_persistsSuggestionsSeparatelyAndKeepsManualChoices() throws Exception {
        when(geminiAnalysisClient.analyze(anyString(), anyString())).thenReturn(
                "{\"category\":\"RAGGING\",\"priority\":\"LOW\",\"summary\":\"Student reports harassment.\","
                        + "\"sentiment\":\"NEGATIVE\"}");
        String request = objectMapper.writeValueAsString(Map.of(
                "title", "Classroom issue",
                "description", "A problem was reported in our classroom.",
                "category", "ACADEMICS",
                "priority", "MEDIUM"));

        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category", is("ACADEMICS")))
                .andExpect(jsonPath("$.priority", is("MEDIUM")))
                .andExpect(jsonPath("$.department", is("CSE")))
                .andExpect(jsonPath("$.aiSuggestedCategory", is("RAGGING")))
                .andExpect(jsonPath("$.aiSuggestedPriority", is("HIGH")))
                .andExpect(jsonPath("$.aiSummary", is("Student reports harassment.")))
                .andExpect(jsonPath("$.sentiment").doesNotExist())
                .andExpect(jsonPath("$.aiAnalysisId").isNumber());

        org.junit.jupiter.api.Assertions.assertEquals(1, suggestionRepository.count());
        org.junit.jupiter.api.Assertions.assertEquals(1, complaintRepository.count());
        var complaint = complaintRepository.findAll().getFirst();
        org.junit.jupiter.api.Assertions.assertEquals(ComplaintSentiment.NEGATIVE, complaint.getSentiment());
        org.junit.jupiter.api.Assertions.assertNotNull(complaint.getSentimentAnalyzedAt());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/api/complaints/" + complaint.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sentiment", is("NEGATIVE")))
                .andExpect(jsonPath("$.sentimentAnalyzedAt").isNotEmpty());
    }

    @Test
    void createComplaint_storesNullSentimentForInvalidSentimentValue() throws Exception {
        when(geminiAnalysisClient.analyze(anyString(), anyString())).thenReturn(
                "{\"category\":\"ACADEMICS\",\"priority\":\"LOW\",\"summary\":\"Course concern.\","
                        + "\"sentiment\":\"ANGRY\"}");
        String request = objectMapper.writeValueAsString(Map.of(
                "title", "Course concern", "description", "Please review the course.", "category", "ACADEMICS"));

        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sentiment").doesNotExist());

        var complaint = complaintRepository.findAll().getFirst();
        org.junit.jupiter.api.Assertions.assertNull(complaint.getSentiment());
        org.junit.jupiter.api.Assertions.assertNull(complaint.getSentimentAnalyzedAt());
    }

    @Test
    void createComplaint_fallsBackWhenGeminiReturnsInvalidAnalysis() throws Exception {
        when(geminiAnalysisClient.analyze(anyString(), anyString())).thenReturn("not-json");
        String request = objectMapper.writeValueAsString(Map.of(
                "title", "Manual complaint",
                "description", "The complaint must still be accepted.",
                "category", "ACADEMICS",
                "priority", "MEDIUM"));

        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category", is("ACADEMICS")))
                .andExpect(jsonPath("$.priority", is("MEDIUM")))
                .andExpect(jsonPath("$.sentiment").doesNotExist())
                .andExpect(jsonPath("$.sentimentAnalyzedAt").doesNotExist());

        org.junit.jupiter.api.Assertions.assertEquals(1, complaintRepository.count());
        org.junit.jupiter.api.Assertions.assertEquals(0, suggestionRepository.count());
    }

    @Test
    void createComplaint_reusesAnalysisOnlyForSameOwnerAndContent() throws Exception {
        when(geminiAnalysisClient.analyze(anyString(), anyString())).thenReturn(
                "{\"category\":\"INFRASTRUCTURE\",\"priority\":\"LOW\",\"summary\":\"First matching analysis.\","
                        + "\"sentiment\":\"POSITIVE\"}",
                "{\"category\":\"ACADEMICS\",\"priority\":\"HIGH\",\"summary\":\"Fresh analysis after mismatch.\"}");
        String title = "Projector not working";
        String description = "The projector in our lecture room is not working.";
        MvcResult analysisResult = mockMvc.perform(post("/api/ai/analyze")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", title, "description", description))))
                .andExpect(status().isOk())
                .andReturn();
        long analysisId = objectMapper.readTree(analysisResult.getResponse().getContentAsString())
                .get("analysisId").asLong();

        String matchingCreate = objectMapper.writeValueAsString(Map.of(
                "title", title,
                "description", description,
                "category", "ACADEMICS",
                "analysisId", analysisId));
        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(matchingCreate))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.aiAnalysisId", is((int) analysisId)))
                .andExpect(jsonPath("$.aiSummary", is("First matching analysis.")));
        org.junit.jupiter.api.Assertions.assertEquals(
                ComplaintSentiment.POSITIVE, complaintRepository.findAll().getFirst().getSentiment());

        String differentContent = objectMapper.writeValueAsString(Map.of(
                "title", title,
                "description", "Different submitted content.",
                "category", "ACADEMICS",
                "analysisId", analysisId));
        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(differentContent))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.aiAnalysisId").value(org.hamcrest.Matchers.not((int) analysisId)))
                .andExpect(jsonPath("$.aiSummary", is("Fresh analysis after mismatch.")));

        String otherOwner = objectMapper.writeValueAsString(Map.of(
                "title", title,
                "description", description,
                "category", "ACADEMICS",
                "analysisId", analysisId));
        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + secondStudentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(otherOwner))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.aiAnalysisId").value(org.hamcrest.Matchers.not((int) analysisId)))
                .andExpect(jsonPath("$.aiSummary", is("Fresh analysis after mismatch.")));

        verify(geminiAnalysisClient, times(2)).analyze(title, description);
        org.junit.jupiter.api.Assertions.assertEquals(3, suggestionRepository.count());
        org.junit.jupiter.api.Assertions.assertEquals(3, complaintRepository.count());
    }

    @Test
    void createComplaint_savesNormallyWhenGeminiUnavailable() throws Exception {
        ReflectionTestUtils.setField(complaintAnalysisService, "apiKey", " ");
        String request = objectMapper.writeValueAsString(Map.of(
                "title", "Manual complaint",
                "description", "Manually classified complaint remains available.",
                "category", "ACADEMICS",
                "priority", "LOW"));

        mockMvc.perform(post("/api/complaints")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category", is("ACADEMICS")))
                .andExpect(jsonPath("$.priority", is("LOW")))
                .andExpect(jsonPath("$.aiAnalysisId").doesNotExist())
                .andExpect(jsonPath("$.aiSuggestedCategory").doesNotExist())
                .andExpect(jsonPath("$.aiSuggestedPriority").doesNotExist())
                .andExpect(jsonPath("$.aiSummary").doesNotExist())
                .andExpect(jsonPath("$.sentiment").doesNotExist())
                .andExpect(jsonPath("$.sentimentAnalyzedAt").doesNotExist());

        org.junit.jupiter.api.Assertions.assertEquals(1, complaintRepository.count());
        org.junit.jupiter.api.Assertions.assertEquals(0, suggestionRepository.count());
        verifyNoInteractions(geminiAnalysisClient);
    }
}
