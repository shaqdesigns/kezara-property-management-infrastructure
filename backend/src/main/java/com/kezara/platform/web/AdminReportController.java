package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.ReportSummary;
import com.kezara.platform.service.ReportingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reports")
@Tag(name = "Admin: reporting & analytics")
@SecurityRequirement(name = "bearerAuth")
public class AdminReportController {

    private final ReportingService reporting;

    public AdminReportController(ReportingService reporting) {
        this.reporting = reporting;
    }

    @GetMapping("/summary")
    @Operation(summary = "Revenue by division, portfolio occupancy, maintenance SLA, and vendor performance")
    public ReportSummary summary() {
        return reporting.summary();
    }
}
