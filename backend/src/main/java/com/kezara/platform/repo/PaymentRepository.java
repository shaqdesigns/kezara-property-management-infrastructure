package com.kezara.platform.repo;

import com.kezara.platform.domain.Payment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    boolean existsByMpesaCodeIgnoreCase(String mpesaCode);

    @EntityGraph(attributePaths = {"tenancy", "tenancy.unit", "tenancy.unit.property", "rentCharge"})
    List<Payment> findByTenancyIdOrderByPaidDateDesc(Long tenancyId);

    @EntityGraph(attributePaths = {"tenancy", "tenancy.unit", "tenancy.unit.property", "rentCharge"})
    List<Payment> findByTenancyUnitPropertyId(Long propertyId);
}
