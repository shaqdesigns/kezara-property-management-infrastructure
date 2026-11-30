package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/projects")
@Tag(name = "Admin: construction projects")
@SecurityRequirement(name = "bearerAuth")
public class AdminProjectController {

    private final ProjectService projects;

    public AdminProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @GetMapping
    @Operation(summary = "List construction projects")
    public List<ProjectView> list() {
        return projects.listAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a construction project")
    public ProjectView create(@Valid @RequestBody ProjectCreate body) {
        return projects.create(body);
    }

    @PostMapping("/from-lead/{leadId}")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Convert a WON quote lead into a construction project")
    public ProjectView convertFromLead(@PathVariable Long leadId, @Valid @RequestBody ConvertLeadRequest body) {
        return projects.convertFromLead(leadId, body);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Full construction project detail (stages, budget, updates, subcontractors, certificates)")
    public ProjectDetail detail(@PathVariable Long id) {
        return projects.detail(id);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update project status")
    public ProjectView updateStatus(@PathVariable Long id, @Valid @RequestBody ProjectStatusUpdate body) {
        return projects.updateStatus(id, body.status());
    }

    @PostMapping("/{id}/stages")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a milestone stage")
    public StageView addStage(@PathVariable Long id, @Valid @RequestBody StageCreate body) {
        return projects.addStage(id, body);
    }

    @PatchMapping("/{id}/stages/{stageId}/status")
    @Operation(summary = "Update milestone stage status")
    public StageView updateStage(@PathVariable Long id, @PathVariable Long stageId,
                                 @Valid @RequestBody StageStatusUpdate body) {
        return projects.updateStageStatus(id, stageId, body.status());
    }

    @PostMapping("/{id}/budget")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a budget line")
    public BudgetLineView addBudgetLine(@PathVariable Long id, @Valid @RequestBody BudgetLineCreate body) {
        return projects.addBudgetLine(id, body);
    }

    @PostMapping("/{id}/updates")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Post a site update")
    public SiteUpdateView addUpdate(@PathVariable Long id, @Valid @RequestBody SiteUpdateCreate body,
                                    @AuthenticationPrincipal AuthUser actor) {
        return projects.addSiteUpdate(id, body, actor);
    }

    @PostMapping("/{id}/subcontractors")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Assign a subcontractor to the project")
    public SubcontractorView addSubcontractor(@PathVariable Long id, @Valid @RequestBody SubcontractorCreate body) {
        return projects.addSubcontractor(id, body);
    }

    @PostMapping("/{id}/certificates")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue a staged payment certificate")
    public CertificateView issueCertificate(@PathVariable Long id, @Valid @RequestBody CertificateCreate body) {
        return projects.issueCertificate(id, body);
    }

    @PostMapping("/{id}/certificates/{certId}/paid")
    @Operation(summary = "Mark a payment certificate PAID")
    public CertificateView markCertificatePaid(@PathVariable Long id, @PathVariable Long certId) {
        return projects.markCertificatePaid(id, certId);
    }
}
