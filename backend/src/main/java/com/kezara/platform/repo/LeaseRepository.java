package com.kezara.platform.repo;

import com.kezara.platform.domain.Lease;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LeaseRepository extends JpaRepository<Lease, Long> {
    Optional<Lease> findByTenancyId(Long tenancyId);
}
