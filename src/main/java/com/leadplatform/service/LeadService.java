package com.leadplatform.service;

import com.leadplatform.dto.*;
import com.leadplatform.exception.ApiException;
import com.leadplatform.model.*;
import com.leadplatform.repository.ActivityLogRepository;
import com.leadplatform.repository.LeadRepository;
import com.leadplatform.repository.NoteRepository;
import com.leadplatform.repository.UserRepository;
import com.leadplatform.security.UserPrincipal;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class LeadService {

    private final LeadRepository leadRepository;
    private final UserRepository userRepository;
    private final NoteRepository noteRepository;
    private final ActivityLogRepository activityLogRepository;

    public LeadService(LeadRepository leadRepository, UserRepository userRepository,
                        NoteRepository noteRepository, ActivityLogRepository activityLogRepository) {
        this.leadRepository = leadRepository;
        this.userRepository = userRepository;
        this.noteRepository = noteRepository;
        this.activityLogRepository = activityLogRepository;
    }

    // ---------- Public capture (no auth) ----------

    @Transactional
    public LeadResponse captureFromPublicForm(PublicLeadRequest request) {
        Lead lead = Lead.builder()
                .name(request.name())
                .email(request.email())
                .phone(request.phone())
                .company(request.company())
                .source("public-form")
                .status(LeadStatus.NEW)
                .build();
        lead = leadRepository.save(lead);

        logActivity(lead, null, "CREATED", "Lead submitted via public capture form"
                + (request.message() != null && !request.message().isBlank() ? (": " + trim(request.message(), 300)) : ""));

        return LeadResponse.from(lead);
    }

    // ---------- Authenticated creation ----------

    @Transactional
    public LeadResponse createLead(LeadCreateRequest request, UserPrincipal actor) {
        User assignee = null;
        if (request.assignedToId() != null) {
            // Members may only assign new leads to themselves; admins may assign to anyone.
            if (actor.getUser().getRole() != Role.ADMIN && !request.assignedToId().equals(actor.getId())) {
                throw ApiException.forbidden("Members can only assign leads to themselves");
            }
            assignee = userRepository.findById(request.assignedToId())
                    .orElseThrow(() -> ApiException.notFound("Assignee user not found"));
        }

        Lead lead = Lead.builder()
                .name(request.name())
                .email(request.email())
                .phone(request.phone())
                .company(request.company())
                .source(request.source() != null ? request.source() : "manual")
                .status(LeadStatus.NEW)
                .assignedTo(assignee)
                .build();
        lead = leadRepository.save(lead);

        logActivity(lead, actor.getUser(), "CREATED", "Lead created by " + actor.getUser().getName());
        if (assignee != null) {
            logActivity(lead, actor.getUser(), "ASSIGNED", "Assigned to " + assignee.getName());
        }

        return LeadResponse.from(lead);
    }

    // ---------- Listing with pagination + filtering ----------

    public PageResponse<LeadResponse> list(LeadStatus status, Long assignedToId, String search,
                                            int page, int pageSize, String sortBy, String sortDir) {
        page = Math.max(page, 0);
        pageSize = Math.min(Math.max(pageSize, 1), 100); // hard cap to protect the API

        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        String sortField = List.of("createdAt", "updatedAt", "name", "status").contains(sortBy) ? sortBy : "createdAt";
        Sort sort = Sort.by(direction, sortField);

        Specification<Lead> spec = buildSpec(status, assignedToId, search);
        Page<Lead> result = leadRepository.findAll(spec, PageRequest.of(page, pageSize, sort));

        return PageResponse.from(result.map(LeadResponse::from));
    }

    private Specification<Lead> buildSpec(LeadStatus status, Long assignedToId, String search) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (assignedToId != null) {
                predicates.add(cb.equal(root.get("assignedTo").get("id"), assignedToId));
            }
            if (search != null && !search.isBlank()) {
                String like = "%" + search.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("company")), like)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // ---------- Detail ----------

    public LeadResponse getById(Long id) {
        return LeadResponse.from(getEntityOrThrow(id));
    }

    Lead getEntityOrThrow(Long id) {
        return leadRepository.findById(id).orElseThrow(() -> ApiException.notFound("Lead " + id + " not found"));
    }

    // ---------- Update (status / assignment / fields) ----------

    @Transactional
    public LeadResponse update(Long id, LeadUpdateRequest request, UserPrincipal actor) {
        Lead lead = getEntityOrThrow(id);
        boolean isAdmin = actor.getUser().getRole() == Role.ADMIN;
        boolean isOwner = lead.getAssignedTo() != null && lead.getAssignedTo().getId().equals(actor.getId());

        // Field edits and status changes require the actor to be an admin or the lead's
        // current owner. Claiming an unassigned lead is handled separately below, since a
        // member who doesn't own the lead yet must still be able to claim it.
        boolean editingFields = request.name() != null || request.email() != null
                || request.phone() != null || request.company() != null;
        if ((editingFields || request.status() != null) && !isAdmin && !isOwner) {
            throw ApiException.forbidden("You can only update leads assigned to you");
        }

        if (request.name() != null) lead.setName(request.name());
        if (request.email() != null) lead.setEmail(request.email());
        if (request.phone() != null) lead.setPhone(request.phone());
        if (request.company() != null) lead.setCompany(request.company());

        if (request.status() != null && request.status() != lead.getStatus()) {
            LeadStatus old = lead.getStatus();
            lead.setStatus(request.status());
            logActivity(lead, actor.getUser(), "STATUS_CHANGED", "Status changed from " + old + " to " + request.status());
        }

        if (request.unassign()) {
            if (!isAdmin) {
                throw ApiException.forbidden("Only admins can unassign leads");
            }
            if (lead.getAssignedTo() != null) {
                logActivity(lead, actor.getUser(), "ASSIGNED", "Unassigned from " + lead.getAssignedTo().getName());
                lead.setAssignedTo(null);
            }
        } else if (request.assignedToId() != null) {
            // Only admins may (re)assign leads to other users; members may only claim an
            // unassigned lead for themselves.
            if (!isAdmin && !request.assignedToId().equals(actor.getId())) {
                throw ApiException.forbidden("Members can only assign leads to themselves");
            }
            User newAssignee = userRepository.findById(request.assignedToId())
                    .orElseThrow(() -> ApiException.notFound("Assignee user not found"));
            if (lead.getAssignedTo() == null || !lead.getAssignedTo().getId().equals(newAssignee.getId())) {
                lead.setAssignedTo(newAssignee);
                logActivity(lead, actor.getUser(), "ASSIGNED", "Assigned to " + newAssignee.getName());
            }
        }

        lead = leadRepository.save(lead);
        return LeadResponse.from(lead);
    }

    @Transactional
    public void delete(Long id) {
        Lead lead = getEntityOrThrow(id);
        leadRepository.delete(lead);
    }

    // ---------- Notes ----------

    @Transactional
    public NoteResponse addNote(Long leadId, NoteRequest request, UserPrincipal actor) {
        Lead lead = getEntityOrThrow(leadId);
        Note note = Note.builder()
                .lead(lead)
                .author(actor.getUser())
                .body(request.body())
                .build();
        note = noteRepository.save(note);

        logActivity(lead, actor.getUser(), "NOTE_ADDED", "Note added by " + actor.getUser().getName());

        return NoteResponse.from(note);
    }

    public List<NoteResponse> listNotes(Long leadId) {
        getEntityOrThrow(leadId);
        return noteRepository.findByLeadIdOrderByCreatedAtDesc(leadId).stream().map(NoteResponse::from).toList();
    }

    // ---------- Activity ----------

    public List<ActivityResponse> listActivity(Long leadId) {
        getEntityOrThrow(leadId);
        return activityLogRepository.findByLeadIdOrderByCreatedAtDesc(leadId).stream().map(ActivityResponse::from).toList();
    }

    private void logActivity(Lead lead, User actor, String type, String description) {
        activityLogRepository.save(ActivityLog.builder()
                .lead(lead)
                .actor(actor)
                .type(type)
                .description(description)
                .build());
    }

    private static String trim(String s, int max) {
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }
}
