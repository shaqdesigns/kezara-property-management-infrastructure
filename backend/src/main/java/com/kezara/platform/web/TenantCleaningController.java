package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.CleaningBookingCreate;
import com.kezara.platform.dto.Dtos.CleaningBookingView;
import com.kezara.platform.dto.Dtos.ServiceItemView;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.CleaningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tenant/cleaning")
@Tag(name = "Tenant: bookable cleaning")
@SecurityRequirement(name = "bearerAuth")
public class TenantCleaningController {

    private final CleaningService cleaning;

    public TenantCleaningController(CleaningService cleaning) {
        this.cleaning = cleaning;
    }

    @GetMapping("/catalog")
    @Operation(summary = "Available cleaning packages with estimated price for the tenant's unit")
    public List<ServiceItemView> catalog(@AuthenticationPrincipal AuthUser tenant) {
        return cleaning.listCatalogForTenant(tenant);
    }

    @GetMapping("/bookings")
    @Operation(summary = "Cleaning bookings made by the signed-in tenant")
    public List<CleaningBookingView> bookings(@AuthenticationPrincipal AuthUser tenant) {
        return cleaning.listTenantBookings(tenant);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Book a cleaning service for the tenant's unit")
    public CleaningBookingView book(@AuthenticationPrincipal AuthUser tenant,
                                    @Valid @RequestBody CleaningBookingCreate body) {
        return cleaning.bookAsTenant(tenant, body);
    }

    @PostMapping("/bookings/{id}/cancel")
    @Operation(summary = "Cancel a pending or confirmed cleaning booking")
    public CleaningBookingView cancel(@AuthenticationPrincipal AuthUser tenant, @PathVariable Long id) {
        return cleaning.cancelAsTenant(tenant, id);
    }
}
