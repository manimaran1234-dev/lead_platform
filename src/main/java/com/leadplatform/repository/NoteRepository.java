package com.leadplatform.repository;

import com.leadplatform.model.Note;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NoteRepository extends JpaRepository<Note, Long> {
    List<Note> findByLeadIdOrderByCreatedAtDesc(Long leadId);
}
