package com.campuscare.ai.service;

import com.campuscare.ai.dto.ComplaintAnalysisRequest;
import com.campuscare.ai.dto.ComplaintAnalysisResponse;
import com.campuscare.ai.entity.ComplaintAiSuggestion;
import com.campuscare.ai.repository.ComplaintAiSuggestionRepository;
import com.campuscare.complaint.entity.ComplaintCategory;
import com.campuscare.complaint.entity.ComplaintPriority;
import com.campuscare.complaint.entity.ComplaintSentiment;
import com.campuscare.complaint.service.ComplaintService;
import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.exception.UnauthorizedException;
import com.campuscare.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ComplaintAnalysisService {

    private static final Set<String> REQUIRED_RESPONSE_FIELDS = Set.of("category", "priority", "summary");
    private static final Set<String> RESPONSE_FIELDS = Set.of("category", "priority", "summary", "sentiment");

    private final GeminiAnalysisClient geminiAnalysisClient;
    private final ComplaintAiSuggestionRepository suggestionRepository;
    private final UserRepository userRepository;
    private final AiAnalysisRateLimiter rateLimiter;
    private final ObjectMapper objectMapper;

    @Value("${app.gemini.api-key:}")
    private String apiKey;

    public ComplaintAnalysisResponse analyze(ComplaintAnalysisRequest request) {
        User caller = currentUser();
        if (caller.getRole() != Role.STUDENT) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only students can request complaint analysis");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new AiAnalysisUnavailableException("Gemini API key is not configured");
        }
        if (!rateLimiter.tryAcquire(caller.getLoginId())) {
            throw new AiRateLimitException();
        }

        String rawResponse = geminiAnalysisClient.analyze(request.getTitle().trim(), request.getDescription().trim());
        ModelSuggestion suggestion = parseAndValidate(rawResponse);
        if (suggestion.category() == ComplaintCategory.RAGGING) {
            suggestion = new ModelSuggestion(
                    suggestion.category(), ComplaintPriority.HIGH, suggestion.summary(), suggestion.sentiment());
        }

        String department = ComplaintService.resolveDepartment(suggestion.category(), caller.getDepartment());
        LocalDateTime now = LocalDateTime.now();
        ComplaintAiSuggestion saved = suggestionRepository.save(ComplaintAiSuggestion.builder()
                .requestedByLoginId(caller.getLoginId())
                .contentHash(contentHash(request.getTitle(), request.getDescription()))
                .suggestedCategory(suggestion.category())
                .suggestedPriority(suggestion.priority())
                .suggestedDepartment(department)
                .summary(suggestion.summary())
                .sentiment(suggestion.sentiment())
                .createdAt(now)
                .build());

        return ComplaintAnalysisResponse.builder()
                .analysisId(saved.getId())
                .suggestedCategory(saved.getSuggestedCategory())
                .suggestedPriority(saved.getSuggestedPriority())
                .suggestedDepartment(saved.getSuggestedDepartment())
                .summary(saved.getSummary())
                .sentiment(saved.getSentiment())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    public Optional<ComplaintAnalysisResponse> findReusableAnalysis(
            Long analysisId, String title, String description) {
        if (analysisId == null) {
            return Optional.empty();
        }
        User caller = currentUser();
        if (caller.getRole() != Role.STUDENT) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only students can use complaint analysis");
        }
        String requestedHash = contentHash(title, description);
        return suggestionRepository.findById(analysisId)
                .filter(suggestion -> suggestion.getRequestedByLoginId().equals(caller.getLoginId()))
                .filter(suggestion -> suggestion.getContentHash() != null
                        && MessageDigest.isEqual(
                                suggestion.getContentHash().getBytes(StandardCharsets.US_ASCII),
                                requestedHash.getBytes(StandardCharsets.US_ASCII)))
                .map(suggestion -> ComplaintAnalysisResponse.builder()
                        .analysisId(suggestion.getId())
                        .suggestedCategory(suggestion.getSuggestedCategory())
                        .suggestedPriority(suggestion.getSuggestedPriority())
                        .suggestedDepartment(suggestion.getSuggestedDepartment())
                        .summary(suggestion.getSummary())
                        .sentiment(suggestion.getSentiment())
                        .createdAt(suggestion.getCreatedAt())
                        .build());
    }

    private String contentHash(String title, String description) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String content = title.trim() + "\n" + description.trim();
            return HexFormat.of().formatHex(digest.digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private ModelSuggestion parseAndValidate(String rawResponse) {
        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            if (root == null || !root.isObject()) {
                throw new AiInvalidResponseException("Gemini analysis response must be a JSON object");
            }
            Set<String> fields = new HashSet<>();
            root.fieldNames().forEachRemaining(fields::add);
            if (!fields.equals(REQUIRED_RESPONSE_FIELDS) && !fields.equals(RESPONSE_FIELDS)) {
                throw new AiInvalidResponseException("Gemini analysis response has missing or extra fields");
            }
            String categoryText = requiredText(root, "category");
            String priorityText = requiredText(root, "priority");
            String summary = requiredText(root, "summary").trim();
            ComplaintSentiment sentiment = parseSentiment(root.get("sentiment"));
            if (summary.length() > 300) {
                throw new AiInvalidResponseException("Gemini summary is too long");
            }
            return new ModelSuggestion(
                    ComplaintCategory.valueOf(categoryText),
                    ComplaintPriority.valueOf(priorityText),
                    summary,
                    sentiment);
        } catch (AiInvalidResponseException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AiInvalidResponseException("Gemini analysis response is invalid");
        }
    }

    private ComplaintSentiment parseSentiment(JsonNode value) {
        if (value == null || !value.isTextual()) {
            return null;
        }
        try {
            return ComplaintSentiment.valueOf(value.asText());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String requiredText(JsonNode root, String field) {
        JsonNode value = root.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new AiInvalidResponseException("Gemini analysis response contains an invalid " + field);
        }
        return value.asText();
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new UnauthorizedException("Authentication required");
        }
        return userRepository.findByLoginId(authentication.getName())
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }

    private record ModelSuggestion(
            ComplaintCategory category,
            ComplaintPriority priority,
            String summary,
            ComplaintSentiment sentiment) {
    }
}
