package com.leadplatform.dto;

import com.leadplatform.model.Lead;
import com.leadplatform.model.LeadStatus;

import java.time.Instant;

public record LeadResponse(
        Long id,
        String name,
        String email,
        String phone,
        String company,
        String source,
        LeadStatus status,
        Long assignedToId,
        String assignedToName,
        Instant createdAt,
        Instant updatedAt
) {
    public static LeadResponse from(Lead l) {
        return new LeadResponse(
                l.getId(),
                l.getName(),
                l.getEmail(),
                l.getPhone(),
                l.getCompany(),
                l.getSource(),
                l.getStatus(),
                l.getAssignedTo() != null ? l.getAssignedTo().getId() : null,
                l.getAssignedTo() != null ? l.getAssignedTo().getName() : null,
                l.getCreatedAt(),
                l.getUpdatedAt()
        );
    }
}
