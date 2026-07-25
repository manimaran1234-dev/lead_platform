package com.leadplatform.dto;

import com.leadplatform.model.Note;

import java.time.Instant;

public record NoteResponse(Long id, String body, String authorName, Long authorId, Instant createdAt) {
    public static NoteResponse from(Note n) {
        return new NoteResponse(n.getId(), n.getBody(), n.getAuthor().getName(), n.getAuthor().getId(), n.getCreatedAt());
    }
}
