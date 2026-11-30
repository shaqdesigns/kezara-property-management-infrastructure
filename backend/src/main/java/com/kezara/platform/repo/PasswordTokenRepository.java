package com.kezara.platform.repo;

import com.kezara.platform.domain.Enums.TokenPurpose;
import com.kezara.platform.domain.PasswordToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PasswordTokenRepository extends JpaRepository<PasswordToken, Long> {
    Optional<PasswordToken> findByTokenHash(String tokenHash);
    List<PasswordToken> findByUserIdAndPurposeAndUsedAtIsNull(Long userId, TokenPurpose purpose);
}
