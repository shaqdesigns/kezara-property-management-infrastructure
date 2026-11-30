package com.kezara.platform.repo;

import com.kezara.platform.domain.PaymentCertificate;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentCertificateRepository extends JpaRepository<PaymentCertificate, Long> {
    boolean existsByReference(String reference);

    @EntityGraph(attributePaths = {"stage"})
    List<PaymentCertificate> findByProjectIdOrderByIssuedAtDesc(Long projectId);
}
