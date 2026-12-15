package com.kezara.platform.web;

import com.kezara.platform.domain.Enums.RequestStatus;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.PortalService;
import com.kezara.platform.service.ProjectService;
import com.kezara.platform.service.PropertyAdminService;
import com.kezara.platform.service.PropertyMediaService;
import com.kezara.platform.service.RentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/landlord")
@Tag(name = "Landlord portal")
@SecurityRequirement(name = "bearerAuth")
public class LandlordController {

    private final PortalService portal;
    private final RentService rent;
    private final ProjectService projects;
    private final PropertyMediaService media;
    private final PropertyAdminService propertyAdmin;

    public LandlordController(PortalService portal, RentService rent, ProjectService projects,
                              PropertyMediaService media, PropertyAdminService propertyAdmin) {
        this.portal = portal;
        this.rent = rent;
        this.projects = projects;
        this.media = media;
        this.propertyAdmin = propertyAdmin;
    }

    @GetMapping("/rent-collection")
    @Operation(summary = "Get the landlord's rent collection details (paybill, till, or M-Pesa phone)")
    public RentCollectionView getRentCollection(@AuthenticationPrincipal AuthUser landlord) {
        return propertyAdmin.getLandlordRentCollection(landlord);
    }

    @PutMapping("/rent-collection")
    @Operation(summary = "Set or update the landlord's rent collection details (visible to their tenants only)")
    public RentCollectionView updateRentCollection(@AuthenticationPrincipal AuthUser landlord,
                                                   @Valid @RequestBody RentCollectionUpdate body) {
        return propertyAdmin.updateLandlordRentCollection(landlord, body);
    }

    @GetMapping("/properties")
    @Operation(summary = "Properties owned by the signed-in landlord")
    public List<PropertyView> properties(@AuthenticationPrincipal AuthUser landlord) {
        return portal.landlordProperties(landlord);
    }

    @GetMapping("/properties/{propertyId}/units")
    @Operation(summary = "Units in one of the landlord's properties")
    public List<UnitView> units(@AuthenticationPrincipal AuthUser landlord, @PathVariable Long propertyId) {
        return portal.landlordPropertyUnits(landlord, propertyId);
    }

    @GetMapping("/tenants")
    @Operation(summary = "Tenancies across the landlord's properties")
    public List<TenancyView> tenants(@AuthenticationPrincipal AuthUser landlord) {
        return portal.landlordTenants(landlord);
    }

    @PostMapping("/tenants")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a tenant account and issue a 72-hour set-password link")
    public TenancyView createTenant(@AuthenticationPrincipal AuthUser landlord,
                                    @Valid @RequestBody TenancyCreate body) {
        return portal.createTenantAsLandlord(landlord, body);
    }

    @PostMapping("/tenants/{tenancyId}/resend-invite")
    @Operation(summary = "Invalidate old invite and send a fresh 72-hour set-password link")
    public TenancyView resendInvite(@AuthenticationPrincipal AuthUser landlord, @PathVariable Long tenancyId) {
        return portal.resendInviteAsLandlord(landlord, tenancyId);
    }

    @PostMapping("/tenancies/{tenancyId}/end")
    @Operation(summary = "End a tenancy and deactivate tenant access")
    public TenancyView endTenancy(@AuthenticationPrincipal AuthUser landlord, @PathVariable Long tenancyId) {
        return portal.endTenancyAsLandlord(landlord, tenancyId);
    }

    @GetMapping("/requests")
    @Operation(summary = "Service requests linked to units in the landlord's properties")
    public List<RequestView> requests(@AuthenticationPrincipal AuthUser landlord,
                                      @RequestParam(required = false) RequestStatus status) {
        return portal.landlordRequests(landlord, status);
    }

    @PostMapping("/requests/{requestId}/approve")
    @Operation(summary = "Approve a tenant repair request or quote")
    public RequestView approve(@AuthenticationPrincipal AuthUser landlord,
                               @PathVariable Long requestId,
                               @Valid @RequestBody(required = false) LandlordApproveRequest body) {
        return portal.approveRequest(landlord, requestId,
                body != null ? body : new LandlordApproveRequest(null, null, null));
    }

    @PostMapping("/requests/{requestId}/decline")
    @Operation(summary = "Decline a tenant repair request with a reason")
    public RequestView decline(@AuthenticationPrincipal AuthUser landlord,
                               @PathVariable Long requestId,
                               @Valid @RequestBody LandlordDeclineRequest body) {
        return portal.declineRequest(landlord, requestId, body);
    }

    @GetMapping("/properties/{propertyId}/approval-rules")
    @Operation(summary = "Get auto-approval rules for a property")
    public ApprovalRuleView getApprovalRule(@AuthenticationPrincipal AuthUser landlord,
                                            @PathVariable Long propertyId) {
        return portal.getApprovalRule(landlord, propertyId);
    }

    @PutMapping("/properties/{propertyId}/approval-rules")
    @Operation(summary = "Update auto-approval spending limit and emergency pre-approval")
    public ApprovalRuleView updateApprovalRule(@AuthenticationPrincipal AuthUser landlord,
                                               @PathVariable Long propertyId,
                                               @Valid @RequestBody ApprovalRuleUpdate body) {
        return portal.updateApprovalRule(landlord, propertyId, body);
    }

    @GetMapping("/payments")
    @Operation(summary = "Tenant M-Pesa payment submissions for landlord confirmation")
    public List<PaymentSubmissionView> payments(@AuthenticationPrincipal AuthUser landlord) {
        return rent.landlordSubmissions(landlord);
    }

    @PostMapping("/payments/{submissionId}/confirm")
    @Operation(summary = "Confirm a tenant M-Pesa payment against your statement")
    public PaymentSubmissionView confirmPayment(@AuthenticationPrincipal AuthUser landlord,
                                                @PathVariable Long submissionId) {
        return rent.confirmSubmission(landlord, submissionId);
    }

    @PostMapping("/payments/{submissionId}/reject")
    @Operation(summary = "Reject a tenant M-Pesa payment submission with a reason")
    public PaymentSubmissionView rejectPayment(@AuthenticationPrincipal AuthUser landlord,
                                               @PathVariable Long submissionId,
                                               @Valid @RequestBody PaymentRejectRequest body) {
        return rent.rejectSubmission(landlord, submissionId, body.reason());
    }

    @GetMapping("/statements")
    @Operation(summary = "Monthly statements for the landlord's properties")
    public List<StatementView> statements(@AuthenticationPrincipal AuthUser landlord) {
        return rent.landlordStatements(landlord);
    }

    @GetMapping("/projects")
    @Operation(summary = "Construction projects owned by the signed-in client")
    public List<ProjectView> projects(@AuthenticationPrincipal AuthUser landlord) {
        return projects.clientProjects(landlord);
    }

    @GetMapping("/projects/{projectId}")
    @Operation(summary = "Construction project progress, site updates, and payment certificates")
    public ProjectDetail projectDetail(@AuthenticationPrincipal AuthUser landlord, @PathVariable Long projectId) {
        return projects.clientProjectDetail(landlord, projectId);
    }

    @GetMapping("/properties/{propertyId}/media")
    @Operation(summary = "List uploaded photos/videos for one of the landlord's properties")
    public List<PropertyMediaView> propertyMedia(@AuthenticationPrincipal AuthUser landlord,
                                                 @PathVariable Long propertyId) {
        return media.listForLandlord(propertyId, landlord);
    }

    @GetMapping("/properties/{propertyId}/media/{mediaId}")
    @Operation(summary = "View a photo/video for one of the landlord's properties")
    public ResponseEntity<Resource> viewPropertyMedia(@AuthenticationPrincipal AuthUser landlord,
                                                      @PathVariable Long propertyId,
                                                      @PathVariable Long mediaId) {
        PropertyMediaService.LoadedMedia loaded = media.loadAuthorized(propertyId, mediaId, landlord);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.meta().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + loaded.meta().getFileName() + "\"")
                .body(loaded.resource());
    }

    @PostMapping("/properties/{propertyId}/confirm-listing")
    @Operation(summary = "Confirm (or unconfirm) that this property and its media may be listed for house hunting")
    public PropertyView confirmListing(@AuthenticationPrincipal AuthUser landlord,
                                       @PathVariable Long propertyId,
                                       @RequestParam(defaultValue = "true") boolean confirmed) {
        return portal.confirmPropertyListing(landlord, propertyId, confirmed);
    }
}
