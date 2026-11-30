package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.Summary;
import com.kezara.platform.dto.Dtos.UserCreate;
import com.kezara.platform.dto.Dtos.UserView;
import com.kezara.platform.service.DashboardService;
import com.kezara.platform.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin: dashboard and staff")
@SecurityRequirement(name = "bearerAuth")
public class AdminMiscController {

    private final DashboardService dashboard;
    private final UserService users;

    public AdminMiscController(DashboardService dashboard, UserService users) {
        this.dashboard = dashboard;
        this.users = users;
    }

    @GetMapping("/dashboard/summary")
    @Operation(summary = "Counts for the dashboard cards")
    public Summary summary() {
        return dashboard.summary();
    }

    @GetMapping("/users")
    @Operation(summary = "Active staff (used by the assign dropdowns)")
    public List<UserView> listUsers() {
        return users.listActive();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a staff account (ADMIN only)")
    public UserView createUser(@Valid @RequestBody UserCreate body) {
        return users.create(body);
    }
}
