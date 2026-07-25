package com.leadplatform.controller;

import com.leadplatform.dto.LeadResponse;
import com.leadplatform.dto.PublicLeadRequest;
import com.leadplatform.service.LeadService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Unauthenticated endpoint used by the public lead-capture form. */
@RestController
@RequestMapping("/api/public")
public class PublicLeadController {

    private final LeadService leadService;

    public PublicLeadController(LeadService leadService) {
        this.leadService = leadService;
    }

    @PostMapping("/leads")
    public ResponseEntity<LeadResponse> capture(@Valid @RequestBody PublicLeadRequest request) {
        LeadResponse created = leadService.captureFromPublicForm(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
