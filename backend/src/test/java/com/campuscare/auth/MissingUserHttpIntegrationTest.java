package com.campuscare.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class MissingUserHttpIntegrationTest {

    private static final String TEST_PASS = "HttpTest@123";

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private String adminToken;
    private String studentToken;

    @BeforeEach
    void setUp() throws Exception {
        ensureReadyUser("HTTP-ADM-001", "HTTP Test Admin", "http.admin@example.test",
                Role.ADMIN, "ADMINISTRATION", null);
        ensureReadyUser("HTTP-STU-001", "HTTP Test Student", "http.student@example.test",
                Role.STUDENT, "CSE", 2);

        adminToken = loginAndGetToken("HTTP-ADM-001", TEST_PASS);
        studentToken = loginAndGetToken("HTTP-STU-001", TEST_PASS);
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

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpHeaders bearerJsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private String loginAndGetToken(String loginId, String password) throws Exception {
        HttpEntity<Map<String, String>> entity = new HttpEntity<>(
                Map.of("loginId", loginId, "password", password),
                bearerJsonHeaders(null));
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/auth/login"), HttpMethod.POST, entity, String.class);
        assertEquals(HttpStatus.OK, response.getStatusCode(),
                "Expected 200 on login, got " + response.getStatusCode() + ": " + response.getBody());
        return objectMapper.readTree(response.getBody()).get("token").asText();
    }

    @Test
    void lookupMissingUserAsAdmin_overRealHttp_returns404Json() throws Exception {
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/auth/user/NO-SUCH-USER-999"),
                HttpMethod.GET,
                new HttpEntity<>(bearerJsonHeaders(adminToken)),
                String.class);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode(),
                "Expected 404 Not Found for missing user lookup, got "
                        + response.getStatusCode() + " body=" + response.getBody());
        JsonNode json = objectMapper.readTree(response.getBody());
        assertEquals(404, json.get("status").asInt());
        assertEquals("NOT_FOUND", json.get("code").asText());
        assertTrue(json.get("message").asText().contains("User not found"));
    }

    @Test
    void lookupBlankLoginIdAsAdmin_overRealHttp_returns400Json() throws Exception {
        URI uri = URI.create(url("/api/auth/user/%20"));
        ResponseEntity<String> response = restTemplate.exchange(
                uri,
                HttpMethod.GET,
                new HttpEntity<>(bearerJsonHeaders(adminToken)),
                String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode(),
                "Expected 400 Bad Request for blank loginId lookup, got "
                        + response.getStatusCode() + " body=" + response.getBody());
        JsonNode json = objectMapper.readTree(response.getBody());
        assertEquals(400, json.get("status").asInt());
        assertNotNull(json.get("message"));
    }

    @Test
    void loginMissingUser_overRealHttp_returns401InvalidCredentials() throws Exception {
        HttpEntity<Map<String, String>> entity = new HttpEntity<>(
                Map.of("loginId", "NO-SUCH-USER-999", "password", "AnyPass@123"),
                bearerJsonHeaders(null));
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/auth/login"), HttpMethod.POST, entity, String.class);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode(),
                "Expected 401 for missing user login, got " + response.getStatusCode() + " body=" + response.getBody());
        JsonNode json = objectMapper.readTree(response.getBody());
        assertEquals(401, json.get("status").asInt());
        assertEquals("INVALID_CREDENTIALS", json.get("code").asText());
    }

    @Test
    void validSignedJwtForDeletedOrMissingUser_overRealHttp_returns401Unauthorized() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String ghostToken = Jwts.builder()
                .subject("DELETED-USER-999")
                .claim("role", Role.ADMIN.name())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();

        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/complaints"),
                HttpMethod.GET,
                new HttpEntity<>(bearerJsonHeaders(ghostToken)),
                String.class);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode(),
                "Expected 401 for JWT belonging to missing user, got "
                        + response.getStatusCode() + " body=" + response.getBody());
        JsonNode json = objectMapper.readTree(response.getBody());
        assertEquals(401, json.get("status").asInt());
        assertEquals("UNAUTHORIZED", json.get("code").asText());
    }

    @Test
    void lookupMissingUserAsStudent_overRealHttp_returns403AccessDenied() throws Exception {
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/auth/user/NO-SUCH-USER-999"),
                HttpMethod.GET,
                new HttpEntity<>(bearerJsonHeaders(studentToken)),
                String.class);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode(),
                "Expected 403 for student looking up another user, got "
                        + response.getStatusCode() + " body=" + response.getBody());
        JsonNode json = objectMapper.readTree(response.getBody());
        assertEquals(403, json.get("status").asInt());
        assertEquals("ACCESS_DENIED", json.get("code").asText());
    }

    @Test
    void getMissingComplaintAsAdmin_overRealHttp_returns404NotFound() throws Exception {
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/complaints/999999"),
                HttpMethod.GET,
                new HttpEntity<>(bearerJsonHeaders(adminToken)),
                String.class);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode(),
                "Expected 404 for missing complaint, got " + response.getStatusCode() + " body=" + response.getBody());
        JsonNode json = objectMapper.readTree(response.getBody());
        assertEquals(404, json.get("status").asInt());
        assertEquals("NOT_FOUND", json.get("code").asText());
    }
}
