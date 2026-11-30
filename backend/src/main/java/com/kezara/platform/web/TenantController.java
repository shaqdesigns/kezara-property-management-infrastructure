package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.PortalService;
import com.kezara.platform.service.RentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tenant")
@Tag(name = "Tenant portal")
@SecurityRequirement(name = "bearerAuth")
public class TenantController {

    private final PortalService portal;
    private final RentService rent;

    public TenantController(PortalService portal, RentService rent) {
        this.portal = portal;
        this.rent = rent;
    }

    @GetMapping("/unit")
    @Operation(summary = "The signed-in tenant's active unit and property")
    public TenantUnitView unit(@AuthenticationPrincipal AuthUser tenant) {
        return portal.tenantUnit(tenant);
    }

    @GetMapping("/requests")
    @Operation(summary = "Service requests submitted by the signed-in tenant")
    public List<RequestView> requests(@AuthenticationPrincipal AuthUser tenant) {
        return portal.tenantRequests(tenant);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a repair request linked to the tenant's unit")
    public RequestView createRequest(@AuthenticationPrincipal AuthUser tenant,
                                     @Valid @RequestBody TenantRequestCreate body) {
        return portal.createTenantRequest(tenant, body);
    }

    @GetMapping("/rent")
    @Operation(summary = "Rent due, landlord paybill details, and payment submission history")
    public TenantRentSummary rent(@AuthenticationPrincipal AuthUser tenant) {
        return rent.tenantRentSummary(tenant);
    }

    @PostMapping("/rent/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit an M-Pesa rent payment record for landlord confirmation")
    public PaymentSubmissionView submitPayment(@AuthenticationPrincipal AuthUser tenant,
                                               @Valid @RequestBody PaymentSubmitRequest body) {
        return rent.submitPayment(tenant, body);
    }
}
