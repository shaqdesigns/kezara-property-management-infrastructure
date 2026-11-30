package com.kezara.platform.repo;

import com.kezara.platform.domain.Statement;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StatementRepository extends JpaRepository<Statement, Long> {
    Optional<Statement> findByPropertyIdAndBillingMonth(Long propertyId, String billingMonth);

    @EntityGraph(attributePaths = {"property"})
    List<Statement> findAllByOrderByBillingMonthDescGeneratedAtDesc();

    @EntityGraph(attributePaths = {"property"})
    List<Statement> findByPropertyClientUserIdOrderByBillingMonthDescGeneratedAtDesc(Long userId);
}
