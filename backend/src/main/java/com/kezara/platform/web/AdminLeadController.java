package com.kezara.platform.web;

import com.kezara.platform.domain.Enums.Division;
import com.kezara.platform.domain.Enums.LeadStatus;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.LeadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/leads")
@Tag(name = "Admin: quote requests (leads)")
@SecurityRequirement(name = "bearerAuth")
public class AdminLeadController {

    private final LeadService leads;

    public AdminLeadController(LeadService leads) {
        this.leads = leads;
    }

    @GetMapping
    @Operation(summary = "List leads, newest first, with optional filters")
    public PageOf<LeadView> list(@RequestParam(required = false) LeadStatus status,
                                 @RequestParam(required = false) Division division,
                                 @RequestParam(required = false) String q,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return leads.search(status, division, q, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One lead with its history and the statuses it may move to")
    public LeadDetail get(@PathVariable Long id) {
        return leads.detail(id);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Move a lead to a new status (only allowed transitions)")
    public LeadView updateStatus(@PathVariable Long id, @Valid @RequestBody LeadStatusUpdate body,
                                 @AuthenticationPrincipal AuthUser actor) {
        return leads.updateStatus(id, body, actor);
    }

    @PatchMapping("/{id}/assignee")
    @Operation(summary = "Assign a lead to a staff member (userId null unassigns)")
    public LeadView assign(@PathVariable Long id, @RequestBody AssignRequest body,
                           @AuthenticationPrincipal AuthUser actor) {
        return leads.assign(id, body, actor);
    }
}
