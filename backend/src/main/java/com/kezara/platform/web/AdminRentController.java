package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.RentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/rent")
@Tag(name = "Admin: rent, paybills & statements")
@SecurityRequirement(name = "bearerAuth")
public class AdminRentController {

    private final RentService rent;

    public AdminRentController(RentService rent) {
        this.rent = rent;
    }

    @GetMapping("/billing")
    @Operation(summary = "List paybill/till and fee settings per property")
    public List<PropertyBillingView> listBilling() {
        return rent.listPropertyBilling();
    }

    @PutMapping("/properties/{propertyId}/billing")
    @Operation(summary = "Set paybill/till and management fee rule for a property")
    public PropertyBillingView updateBilling(@PathVariable Long propertyId,
                                             @Valid @RequestBody PropertyBillingUpdate body) {
        return rent.updatePropertyBilling(propertyId, body);
    }

    @PutMapping("/tenancies/{tenancyId}/lease")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Set or update lease rent terms for a tenancy")
    public void upsertLease(@PathVariable Long tenancyId, @Valid @RequestBody LeaseUpsert body) {
        rent.upsertLease(tenancyId, body);
    }

    @PostMapping("/charges/generate")
    @Operation(summary = "Generate monthly rent charges for all active leases (YYYY-MM)")
    public Map<String, Integer> generateCharges(@RequestParam String billingMonth) {
        return Map.of("created", rent.generateMonthlyCharges(billingMonth));
    }

    @GetMapping("/statements")
    @Operation(summary = "List all monthly landlord statements")
    public List<StatementView> listStatements() {
        return rent.listAllStatements();
    }

    @PostMapping("/statements")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Generate a monthly landlord statement and company fee invoice")
    public StatementView generateStatement(@Valid @RequestBody StatementGenerateRequest body,
                                           @AuthenticationPrincipal AuthUser actor) {
        return rent.generateStatement(body.propertyId(), body.billingMonth(), actor);
    }

    @GetMapping("/invoices")
    @Operation(summary = "List company management fee invoices")
    public List<FeeInvoiceView> listInvoices() {
        return rent.listAllFeeInvoices();
    }

    @PostMapping("/invoices/{invoiceId}/paid")
    @Operation(summary = "Mark a company fee invoice as PAID")
    public FeeInvoiceView markPaid(@PathVariable Long invoiceId) {
        return rent.markInvoicePaid(invoiceId);
    }
}
