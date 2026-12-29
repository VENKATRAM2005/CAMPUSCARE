package com.campuscare.complaint.dto;

import com.campuscare.complaint.entity.ComplaintCategory;
import com.campuscare.complaint.entity.ComplaintPriority;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = false)
public class ComplaintClassificationUpdateRequest {

    @NotNull(message = "Category is required")
    private ComplaintCategory category;

    private ComplaintPriority priority;

    @JsonAnySetter
    void rejectUnknownField(String key, Object value) {
        throw new com.campuscare.exception.BadRequestException(
                "Unrecognized or disallowed field: " + key);
    }
}
