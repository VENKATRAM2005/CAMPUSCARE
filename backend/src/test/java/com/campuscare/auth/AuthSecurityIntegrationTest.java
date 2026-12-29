package com.campuscare.auth;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
class AuthSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    void resetSeedUsersState() {
        resetUser("TEST-STUDENT-A", "Temp@123", true, true);
        resetUser("TEST-STUDENT-B", "Temp@123", true, true);
        resetUser("ADM001", "Temp@123", true, true);
    }

    private void resetUser(String loginId, String rawPassword, boolean firstLogin, boolean enabled) {
        User user = userRepository.findByLoginId(loginId).orElseGet(() -> User.builder()
                .loginId(loginId)
                .name("TEST-STUDENT-A".equals(loginId) ? "Test Student A"
                        : "TEST-STUDENT-B".equals(loginId) ? "Test Student B" : "Test Admin")
                .email(loginId.toLowerCase() + "@example.test")
                .role("ADM001".equals(loginId) ? Role.ADMIN : Role.STUDENT)
                .department("ADM001".equals(loginId) ? "ADMINISTRATION" : "CSE")
                .year("ADM001".equals(loginId) ? null : 4)
                .firstLogin(firstLogin)
                .enabled(enabled)
                .build());
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setFirstLogin(firstLogin);
        user.setEnabled(enabled);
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

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    private void completeFirstLoginChangePassword(String loginId, String oldPassword, String newPassword)
            throws Exception {
        String token = loginAndGetToken(loginId, oldPassword);
        mockMvc.perform(put("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", oldPassword,
                                "newPassword", newPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstLogin", is(false)));
    }

    @Test
    void loginOk_returnsExpectedFieldsAndJwtClaims() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", "TEST-STUDENT-A",
                                "password", "Temp@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()))
                .andExpect(jsonPath("$.loginId", is("TEST-STUDENT-A")))
                .andExpect(jsonPath("$.name", is("Test Student A")))
                .andExpect(jsonPath("$.role", is("STUDENT")))
                .andExpect(jsonPath("$.department", is("CSE")))
                .andExpect(jsonPath("$.year", is(4)))
                .andExpect(jsonPath("$.firstLogin", is(true)))
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();

        assertEquals("TEST-STUDENT-A", claims.getSubject());
        assertEquals("STUDENT", claims.get("role", String.class));
    }

    @Test
    void loginWrongPassword_returns401Json() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", "TEST-STUDENT-A",
                                "password", "Wrong@123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("Unauthorized")))
                .andExpect(jsonPath("$.code", is("INVALID_CREDENTIALS")));
    }

    @Test
    void loginDisabledAccount_returns401Json() throws Exception {
        resetUser("TEST-STUDENT-B", "Temp@123", false, false);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", "TEST-STUDENT-B",
                                "password", "Temp@123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.code", is("ACCOUNT_DISABLED")));
    }

    @Test
    void registerWithoutToken_returns401Json() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", "NEW001",
                                "name", "New User",
                                "email", "new001@example.test",
                                "password", "Strong@123",
                                "role", "STUDENT",
                                "department", "CSE",
                                "year", 1))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("Unauthorized")))
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED")));
    }

    @Test
    void registerAsStudent_returns403Json() throws Exception {
        completeFirstLoginChangePassword("TEST-STUDENT-A", "Temp@123", "Student@123");
        String studentToken = loginAndGetToken("TEST-STUDENT-A", "Student@123");

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", "NEW002",
                                "name", "New User 2",
                                "email", "new002@example.test",
                                "password", "Strong@123",
                                "role", "STUDENT",
                                "department", "CSE",
                                "year", 1))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.error", is("Forbidden")))
                .andExpect(jsonPath("$.code", is("ACCESS_DENIED")));
    }

    @Test
    void registerAsAdmin_returns201_andDuplicateReturns409() throws Exception {
        completeFirstLoginChangePassword("ADM001", "Temp@123", "Admin@1234");
        String adminToken = loginAndGetToken("ADM001", "Admin@1234");

        String payload = objectMapper.writeValueAsString(Map.of(
                "loginId", "REG100",
                "name", "Registered Student",
                "email", "reg100@example.test",
                "password", "ValidPass@1",
                "role", Role.STUDENT.name(),
                "department", "CSE",
                "year", 2));

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.code", is("CONFLICT")));
    }

    @Test
    void registerWithEmptyEmail_returns400() throws Exception {
        completeFirstLoginChangePassword("ADM001", "Temp@123", "Admin@1234");
        String adminToken = loginAndGetToken("ADM001", "Admin@1234");

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", "REG101",
                                "name", "Empty Email User",
                                "email", "",
                                "password", "ValidPass@1",
                                "role", Role.STUDENT.name(),
                                "department", "CSE",
                                "year", 2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.validationErrors.email", notNullValue()));
    }

    @Test
    void firstLoginUser_blockedFromOtherEndpoints_thenUnblockedAfterChangePassword() throws Exception {
        String token = loginAndGetToken("TEST-STUDENT-A", "Temp@123");

        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.code", is("PASSWORD_CHANGE_REQUIRED")));

        mockMvc.perform(get("/api/auth/user/TEST-STUDENT-A")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.code", is("PASSWORD_CHANGE_REQUIRED")));

        mockMvc.perform(put("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "Temp@123",
                                "newPassword", "NewPass@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstLogin", is(false)));

        User updated = userRepository.findByLoginId("TEST-STUDENT-A").orElseThrow();
        assertFalse(updated.getFirstLogin());

        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/user/TEST-STUDENT-A")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Test Student A")));
    }

    @Test
    void userACannotChangeUserBPassword() throws Exception {
        completeFirstLoginChangePassword("TEST-STUDENT-A", "Temp@123", "UserA@1234");
        String userAToken = loginAndGetToken("TEST-STUDENT-A", "UserA@1234");

        mockMvc.perform(put("/api/auth/change-password")
                        .header("Authorization", "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "loginId", "TEST-STUDENT-B",
                                "oldPassword", "Temp@123",
                                "newPassword", "Hacked@123"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.code", is("ACCESS_DENIED")));

        // Confirm User B's original password still works.
        loginAndGetToken("TEST-STUDENT-B", "Temp@123");
    }

    @Test
    void getUserByLoginId_allowsSelfOrAdmin_forbidsOthers() throws Exception {
        completeFirstLoginChangePassword("TEST-STUDENT-A", "Temp@123", "StudentA@1");
        completeFirstLoginChangePassword("ADM001", "Temp@123", "AdminUser@1");

        String studentToken = loginAndGetToken("TEST-STUDENT-A", "StudentA@1");
        String adminToken = loginAndGetToken("ADM001", "AdminUser@1");

        mockMvc.perform(get("/api/auth/user/TEST-STUDENT-A")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Test Student A")));

        mockMvc.perform(get("/api/auth/user/TEST-STUDENT-B")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.code", is("ACCESS_DENIED")));

        mockMvc.perform(get("/api/auth/user/TEST-STUDENT-B")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Test Student B")));
    }

    @Test
    void expiredOrGarbageToken_returns401JsonNot500() throws Exception {
        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer not-a-valid-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED")));

        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String expiredToken = Jwts.builder()
                .subject("TEST-STUDENT-A")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();

        mockMvc.perform(get("/api/complaints")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED")));
    }

    @Test
    void corsPreflight_allowsConfiguredOrigin_blocksDisallowedOrigin() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Content-Type, Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "http://evil.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }
}
