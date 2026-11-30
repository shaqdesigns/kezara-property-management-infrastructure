package com.kezara.platform.repo;

import com.kezara.platform.domain.Enums.SubmissionStatus;
import com.kezara.platform.domain.PaymentSubmission;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentSubmissionRepository extends JpaRepository<PaymentSubmission, Long> {
    boolean existsByMpesaCodeIgnoreCaseAndStatus(String mpesaCode, SubmissionStatus status);

    @EntityGraph(attributePaths = {"tenancy", "tenancy.tenant", "tenancy.unit", "tenancy.unit.property", "rentCharge"})
    List<PaymentSubmission> findByTenancyIdOrderByCreatedAtDesc(Long tenancyId);

    @EntityGraph(attributePaths = {"tenancy", "tenancy.tenant", "tenancy.unit", "tenancy.unit.property", "rentCharge"})
    List<PaymentSubmission> findByTenancyUnitPropertyClientUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"tenancy", "tenancy.tenant", "tenancy.unit", "tenancy.unit.property", "rentCharge"})
    Optional<PaymentSubmission> findByIdAndTenancyUnitPropertyClientUserId(Long id, Long userId);
}
