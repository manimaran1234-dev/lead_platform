package com.leadplatform.dto;

import com.leadplatform.model.ActivityLog;

import java.time.Instant;

public record ActivityResponse(Long id, String type, String description, String actorName, Instant createdAt) {
    public static ActivityResponse from(ActivityLog a) {
        return new ActivityResponse(
                a.getId(),
                a.getType(),
                a.getDescription(),
                a.getActor() != null ? a.getActor().getName() : "Public form",
                a.getCreatedAt()
        );
    }
}
