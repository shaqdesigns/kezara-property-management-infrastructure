package com.kezara.platform.repo;

import com.kezara.platform.domain.Enums.TenancyStatus;
import com.kezara.platform.domain.Tenancy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TenancyRepository extends JpaRepository<Tenancy, Long> {
    List<Tenancy> findByUnitPropertyIdOrderByStartDateDesc(Long propertyId);
    List<Tenancy> findByUnitPropertyClientUserIdOrderByStartDateDesc(Long userId);
    Optional<Tenancy> findFirstByTenantIdAndStatusOrderByStartDateDesc(Long tenantId, TenancyStatus status);
    List<Tenancy> findByTenantIdOrderByStartDateDesc(Long tenantId);
    boolean existsByUnitIdAndStatus(Long unitId, TenancyStatus status);
    boolean existsByTenantIdAndStatus(Long tenantId, TenancyStatus status);
    Optional<Tenancy> findByIdAndUnitPropertyClientUserId(Long id, Long userId);
}
