package com.kezara.platform.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Typed view of the kezara.* properties. Startup fails if a required secret is missing or too weak. */
@Validated
@ConfigurationProperties(prefix = "kezara")
public record AppProperties(@Valid @NotNull Security security, @Valid @NotNull Bootstrap bootstrap) {

    public record Security(
            @NotBlank @Size(min = 32, message = "JWT_SECRET must be at least 32 characters") String jwtSecret,
            @Min(5) int jwtTtlMinutes,
            @NotBlank String publicApiKey) {}

    public record Bootstrap(String adminName, String adminEmail, String adminPassword) {}
}
