package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.TokenPurpose;
import com.kezara.platform.domain.PasswordToken;
import com.kezara.platform.domain.User;
import com.kezara.platform.repo.PasswordTokenRepository;
import com.kezara.platform.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * Issues and consumes one-time 72-hour set-password / reset tokens.
 * Raw tokens are returned only to the notification layer (never stored or logged).
 */
@Service
public class PasswordTokenService {

    private static final Duration TOKEN_TTL = Duration.ofHours(72);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PasswordTokenRepository tokens;
    private final NotificationService notifier;

    public PasswordTokenService(PasswordTokenRepository tokens, NotificationService notifier) {
        this.tokens = tokens;
        this.notifier = notifier;
    }

    @Transactional
    public String issue(User user, TokenPurpose purpose, User createdBy) {
        Instant now = Instant.now();
        // Invalidate any prior unused tokens for this user and purpose.
        List<PasswordToken> open = tokens.findByUserIdAndPurposeAndUsedAtIsNull(user.getId(), purpose);
        for (PasswordToken old : open) {
            old.setUsedAt(now);
        }
        if (!open.isEmpty()) {
            tokens.saveAll(open);
        }

        byte[] rawBytes = new byte[32];
        RANDOM.nextBytes(rawBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);

        PasswordToken pt = new PasswordToken();
        pt.setUser(user);
        pt.setTokenHash(sha256(rawToken));
        pt.setPurpose(purpose);
        pt.setExpiresAt(now.plus(TOKEN_TTL));
        pt.setCreatedBy(createdBy);
        tokens.save(pt);

        notifier.passwordTokenIssued(user, purpose, rawToken);
        return rawToken;
    }

    @Transactional
    public PasswordToken consume(String rawToken) {
        String hash = sha256(rawToken.trim());
        PasswordToken pt = tokens.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "This password link is invalid or has expired"));
        Instant now = Instant.now();
        if (pt.getUsedAt() != null || pt.getExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This password link is invalid or has expired");
        }
        pt.setUsedAt(now);
        return tokens.save(pt);
    }

    public static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
