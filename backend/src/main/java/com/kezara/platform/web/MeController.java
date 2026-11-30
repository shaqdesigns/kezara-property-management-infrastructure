package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.MeProfileView;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.PortalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Signed-in user profile")
@SecurityRequirement(name = "bearerAuth")
public class MeController {

    private final PortalService portal;

    public MeController(PortalService portal) {
        this.portal = portal;
    }

    @GetMapping("/profile")
    @Operation(summary = "Profile and role-scoped property or unit summary")
    public MeProfileView profile(@AuthenticationPrincipal AuthUser user) {
        return portal.profile(user);
    }
}
