package com.kezara.platform.web;

import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in; returns a bearer token")
    public LoginResult login(@Valid @RequestBody LoginRequest body) {
        return auth.login(body);
    }

    @PostMapping("/set-password")
    @Operation(summary = "Set password using a one-time invite or reset token")
    public MessageResponse setPassword(@Valid @RequestBody SetPasswordRequest body) {
        return auth.setPassword(body);
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Request a one-time password reset link")
    public MessageResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest body) {
        return auth.forgotPassword(body);
    }

    @PostMapping("/change-password")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Change password while signed in")
    public MessageResponse changePassword(@AuthenticationPrincipal AuthUser user,
                                          @Valid @RequestBody ChangePasswordRequest body) {
        return auth.changePassword(user, body);
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "The signed-in user")
    public UserView me(@AuthenticationPrincipal AuthUser user) {
        return new UserView(user.id(), user.fullName(), user.email(), user.role(), true);
    }
}
