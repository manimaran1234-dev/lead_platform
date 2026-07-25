package com.leadplatform.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload accepted from the public, unauthenticated capture form. Kept minimal on purpose. */
public record PublicLeadRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Email @Size(max = 200) String email,
        @Size(max = 50) String phone,
        @Size(max = 200) String company,
        @Size(max = 2000) String message
) {}
