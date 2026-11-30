package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.TokenPurpose;
import com.kezara.platform.domain.PasswordToken;
import com.kezara.platform.domain.User;
import com.kezara.platform.dto.Dtos.*;
import com.kezara.platform.repo.UserRepository;
import com.kezara.platform.security.AuthUser;
import com.kezara.platform.security.JwtService;
import com.kezara.platform.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCKOUT_DURATION = Duration.ofMinutes(15);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final PasswordTokenService tokenService;
    /** Compared against when the email is unknown, so response time does not reveal which emails exist. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt,
                       PasswordTokenService tokenService) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.tokenService = tokenService;
        this.dummyHash = encoder.encode("not-a-real-password-for-timing-only");
    }

    @Transactional
    public LoginResult login(LoginRequest in) {
        User u = users.findByEmailIgnoreCase(in.email().trim()).orElse(null);
        Instant now = Instant.now();

        if (u != null && u.getLockedUntil() != null && u.getLockedUntil().isAfter(now)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "Account temporarily locked due to repeated failed attempts. Try again later.");
        }

        boolean passwordOk = encoder.matches(in.password(), u != null ? u.getPasswordHash() : dummyHash);
        if (u == null || !u.isActive() || !passwordOk) {
            if (u != null && u.isActive()) {
                int attempts = u.getFailedLoginAttempts() + 1;
                u.setFailedLoginAttempts(attempts);
                if (attempts >= MAX_FAILED_ATTEMPTS) {
                    u.setLockedUntil(now.plus(LOCKOUT_DURATION));
                }
                users.save(u);
            }
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Incorrect email or password");
        }

        if (u.getFailedLoginAttempts() > 0 || u.getLockedUntil() != null) {
            u.setFailedLoginAttempts(0);
            u.setLockedUntil(null);
            users.save(u);
        }

        JwtService.Issued issued = jwt.issue(u);
        return new LoginResult(issued.token(), issued.expiresAt(), u.getFullName(), u.getRole());
    }

    @Transactional
    public MessageResponse setPassword(SetPasswordRequest in) {
        PasswordToken pt = tokenService.consume(in.token());
        User u = pt.getUser();
        if (!u.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is no longer active");
        }
        if (u.getPrivacyConsentAt() == null) {
            if (!in.consent()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Please accept the privacy notice to continue");
            }
            u.setPrivacyConsentAt(Instant.now());
        }
        u.setPasswordHash(encoder.encode(in.newPassword()));
        u.setFailedLoginAttempts(0);
        u.setLockedUntil(null);
        users.save(u);
        return new MessageResponse("Your password has been set. You can now sign in.");
    }

    @Transactional
    public MessageResponse forgotPassword(ForgotPasswordRequest in) {
        users.findByEmailIgnoreCase(in.email().trim())
                .filter(User::isActive)
                .ifPresent(u -> tokenService.issue(u, TokenPurpose.RESET, null));
        return new MessageResponse("If an active account matches that email, a reset link has been sent.");
    }

    @Transactional
    public MessageResponse changePassword(AuthUser principal, ChangePasswordRequest in) {
        User u = users.findById(principal.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (!encoder.matches(in.currentPassword(), u.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        u.setPasswordHash(encoder.encode(in.newPassword()));
        users.save(u);
        return new MessageResponse("Password updated.");
    }
}
