package com.kezara.platform.web;

import com.kezara.platform.domain.Enums.RequestCategory;
import com.kezara.platform.domain.Enums.RequestStatus;
import com.kezara.platform.domain.Enums.Urgency;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.ServiceRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/requests")
@Tag(name = "Admin: service requests")
@SecurityRequirement(name = "bearerAuth")
public class AdminRequestController {

    private final ServiceRequestService requests;

    public AdminRequestController(ServiceRequestService requests) {
        this.requests = requests;
    }

    @GetMapping
    @Operation(summary = "List service requests, newest first, with optional filters")
    public PageOf<RequestView> list(@RequestParam(required = false) RequestStatus status,
                                    @RequestParam(required = false) Urgency urgency,
                                    @RequestParam(required = false) RequestCategory category,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return requests.search(status, urgency, category, q, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One request with its history and the statuses it may move to")
    public RequestDetail get(@PathVariable Long id) {
        return requests.detail(id);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Move a request to a new status (only allowed transitions)")
    public RequestView updateStatus(@PathVariable Long id, @Valid @RequestBody RequestStatusUpdate body,
                                    @AuthenticationPrincipal AuthUser actor) {
        return requests.updateStatus(id, body, actor);
    }

    @PatchMapping("/{id}/assignee")
    @Operation(summary = "Assign a request to a staff member (userId null unassigns)")
    public RequestView assign(@PathVariable Long id, @RequestBody AssignRequest body,
                              @AuthenticationPrincipal AuthUser actor) {
        return requests.assign(id, body, actor);
    }

    @PostMapping("/{id}/quote")
    @Operation(summary = "Quote a repair job (auto-approves if under property limit)")
    public RequestView quote(@PathVariable Long id, @Valid @RequestBody QuoteRequest body,
                             @AuthenticationPrincipal AuthUser actor) {
        return requests.quote(id, body, actor);
    }

    @PostMapping("/{id}/schedule")
    @Operation(summary = "Schedule a technician/vendor and date/time slot")
    public RequestView schedule(@PathVariable Long id, @Valid @RequestBody ScheduleRequest body,
                                @AuthenticationPrincipal AuthUser actor) {
        return requests.schedule(id, body, actor);
    }

    @PostMapping("/{id}/complete")
    @Operation(summary = "Mark a scheduled/in-progress job complete with final cost and notes")
    public RequestView complete(@PathVariable Long id, @RequestBody(required = false) CompleteRequest body,
                                @AuthenticationPrincipal AuthUser actor) {
        return requests.complete(id, body != null ? body : new CompleteRequest(null, null), actor);
    }

    @PostMapping("/{id}/remind-landlord")
    @Operation(summary = "Send an approval reminder notification to the landlord")
    public RequestView remindLandlord(@PathVariable Long id, @AuthenticationPrincipal AuthUser actor) {
        return requests.remindLandlord(id, actor);
    }
}
