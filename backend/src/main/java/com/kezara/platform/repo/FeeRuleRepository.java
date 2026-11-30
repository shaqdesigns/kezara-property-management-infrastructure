package com.kezara.platform.repo;

import com.kezara.platform.domain.FeeRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FeeRuleRepository extends JpaRepository<FeeRule, Long> {
    Optional<FeeRule> findByPropertyId(Long propertyId);
}
