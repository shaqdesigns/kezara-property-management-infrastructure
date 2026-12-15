package com.kezara.platform.web;

import com.kezara.platform.domain.Enums.RequestCategory;
import com.kezara.platform.dto.Dtos.VendorCreate;
import com.kezara.platform.dto.Dtos.VendorView;
import com.kezara.platform.service.VendorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/vendors")
@Tag(name = "Admin: technicians & vendors")
@SecurityRequirement(name = "bearerAuth")
public class AdminVendorController {

    private final VendorService vendors;

    public AdminVendorController(VendorService vendors) {
        this.vendors = vendors;
    }

    @GetMapping
    @Operation(summary = "List technicians and vendors")
    public List<VendorView> list(@RequestParam(defaultValue = "false") boolean activeOnly,
                                 @RequestParam(required = false) RequestCategory trade) {
        return vendors.listAll(activeOnly, trade);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a technician or vendor")
    public VendorView create(@Valid @RequestBody VendorCreate body) {
        return vendors.create(body);
    }

    @PostMapping("/{id}/toggle")
    @Operation(summary = "Activate or deactivate a vendor")
    public VendorView toggle(@PathVariable Long id) {
        return vendors.toggleActive(id);
    }
}
