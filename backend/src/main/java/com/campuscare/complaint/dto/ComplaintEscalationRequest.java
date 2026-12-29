package com.campuscare.complaint.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = false)
public class ComplaintEscalationRequest {

    @NotBlank(message = "Escalation reason is required")
    @Size(max = 1000, message = "Escalation reason must be at most 1000 characters")
    private String reason;

    @JsonAnySetter
    void rejectUnknownField(String key, Object value) {
        throw new com.campuscare.exception.BadRequestException(
                "Unrecognized or disallowed field: " + key);
    }
}
