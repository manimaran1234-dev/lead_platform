package com.leadplatform.controller;

import com.leadplatform.dto.*;
import com.leadplatform.model.LeadStatus;
import com.leadplatform.security.UserPrincipal;
import com.leadplatform.service.LeadService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Authenticated leads API. Every method requires a valid JWT (enforced by SecurityConfig).
 * Role- and ownership-based rules are enforced here (@PreAuthorize) and in LeadService.
 */
@RestController
@RequestMapping("/api/leads")
public class LeadController {

    private final LeadService leadService;

    public LeadController(LeadService leadService) {
        this.leadService = leadService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<LeadResponse>> list(
            @RequestParam(required = false) LeadStatus status,
            @RequestParam(required = false) Long assignedToId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir
    ) {
        return ResponseEntity.ok(leadService.list(status, assignedToId, search, page, pageSize, sortBy, sortDir));
    }

    @GetMapping("/{id}")
    public ResponseEntity<LeadResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(leadService.getById(id));
    }

    @PostMapping
    public ResponseEntity<LeadResponse> create(@Valid @RequestBody LeadCreateRequest request,
                                                @AuthenticationPrincipal UserPrincipal actor) {
        LeadResponse created = leadService.createLead(request, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{id}")
    public ResponseEntity<LeadResponse> update(@PathVariable Long id,
                                                @RequestBody LeadUpdateRequest request,
                                                @AuthenticationPrincipal UserPrincipal actor) {
        return ResponseEntity.ok(leadService.update(id, request, actor));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        leadService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/notes")
    public ResponseEntity<List<NoteResponse>> listNotes(@PathVariable Long id) {
        return ResponseEntity.ok(leadService.listNotes(id));
    }

    @PostMapping("/{id}/notes")
    public ResponseEntity<NoteResponse> addNote(@PathVariable Long id,
                                                 @Valid @RequestBody NoteRequest request,
                                                 @AuthenticationPrincipal UserPrincipal actor) {
        NoteResponse note = leadService.addNote(id, request, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(note);
    }

    @GetMapping("/{id}/activity")
    public ResponseEntity<List<ActivityResponse>> listActivity(@PathVariable Long id) {
        return ResponseEntity.ok(leadService.listActivity(id));
    }
}
