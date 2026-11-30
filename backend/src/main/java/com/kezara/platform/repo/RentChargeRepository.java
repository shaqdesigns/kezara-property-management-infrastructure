package com.kezara.platform.repo;

import com.kezara.platform.domain.RentCharge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RentChargeRepository extends JpaRepository<RentCharge, Long> {
    Optional<RentCharge> findByLeaseIdAndBillingMonth(Long leaseId, String billingMonth);
    List<RentCharge> findByLeaseTenancyIdOrderByBillingMonthDesc(Long tenancyId);
    List<RentCharge> findByLeaseTenancyUnitPropertyIdOrderByBillingMonthDesc(Long propertyId);
}
