package com.kezara.platform.repo;

import com.kezara.platform.domain.ApprovalRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApprovalRuleRepository extends JpaRepository<ApprovalRule, Long> {
    Optional<ApprovalRule> findByPropertyId(Long propertyId);
}
