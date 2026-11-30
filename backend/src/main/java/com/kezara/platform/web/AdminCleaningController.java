package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.service.CleaningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/cleaning")
@Tag(name = "Admin: cleaning catalog & bookings")
@SecurityRequirement(name = "bearerAuth")
public class AdminCleaningController {

    private final CleaningService cleaning;

    public AdminCleaningController(CleaningService cleaning) {
        this.cleaning = cleaning;
    }

    @GetMapping("/catalog")
    @Operation(summary = "List all cleaning packages")
    public List<ServiceItemView> catalog() {
        return cleaning.listCatalogForAdmin();
    }

    @PostMapping("/catalog")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a cleaning package to the catalog")
    public ServiceItemView createItem(@Valid @RequestBody ServiceItemCreate body) {
        return cleaning.createCatalogItem(body);
    }

    @PutMapping("/catalog/{id}")
    @Operation(summary = "Edit prices and details of a cleaning package")
    public ServiceItemView updateItem(@PathVariable Long id, @Valid @RequestBody ServiceItemUpdate body) {
        return cleaning.updateCatalogItem(id, body);
    }

    @PostMapping("/catalog/{id}/toggle")
    @Operation(summary = "Activate or deactivate a cleaning package")
    public ServiceItemView toggleItem(@PathVariable Long id) {
        return cleaning.toggleCatalogItem(id);
    }

    @GetMapping("/bookings")
    @Operation(summary = "List all cleaning bookings")
    public List<CleaningBookingView> bookings() {
        return cleaning.listAllBookings();
    }

    @PostMapping("/bookings/{id}/status")
    @Operation(summary = "Confirm, assign cleaner, complete, or cancel a cleaning booking")
    public CleaningBookingView updateBooking(@PathVariable Long id, @Valid @RequestBody CleaningBookingAction body) {
        return cleaning.updateBooking(id, body);
    }
}
