package com.leadplatform.dto;

import com.leadplatform.model.LeadStatus;

/**
 * Partial-update payload for a lead. Any null field is left unchanged, letting the same
 * endpoint handle status changes, reassignment, or plain field edits independently.
 */
public record LeadUpdateRequest(
        String name,
        String email,
        String phone,
        String company,
        LeadStatus status,
        Long assignedToId,
        boolean unassign
) {}
