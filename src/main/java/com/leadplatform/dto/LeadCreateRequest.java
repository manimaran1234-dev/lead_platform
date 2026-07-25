package com.leadplatform.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Payload for authenticated users manually creating a lead (e.g. from a referral or import). */
public record LeadCreateRequest(
        @NotBlank String name,
        @NotBlank @Email String email,
        String phone,
        String company,
        String source,
        Long assignedToId
) {}
