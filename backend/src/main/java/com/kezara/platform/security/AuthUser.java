package com.kezara.platform.security;

import com.kezara.platform.domain.Enums.Role;

/** The signed-in staff member, available in controllers through @AuthenticationPrincipal. */
public record AuthUser(Long id, String email, String fullName, Role role) {}
