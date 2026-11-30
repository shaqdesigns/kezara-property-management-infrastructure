package com.kezara.platform.repo;

import com.kezara.platform.domain.FeeInvoice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FeeInvoiceRepository extends JpaRepository<FeeInvoice, Long> {
    boolean existsByReference(String reference);

    @EntityGraph(attributePaths = {"property"})
    List<FeeInvoice> findAllByOrderByBillingMonthDescCreatedAtDesc();
}
