package com.kezara.platform.repo;

import com.kezara.platform.domain.PropertyUnit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PropertyUnitRepository extends JpaRepository<PropertyUnit, Long> {
    List<PropertyUnit> findByPropertyIdOrderByUnitNumberAsc(Long propertyId);
    Optional<PropertyUnit> findByPropertyIdAndUnitNumberIgnoreCase(Long propertyId, String unitNumber);
    boolean existsByPropertyIdAndUnitNumberIgnoreCase(Long propertyId, String unitNumber);
    Optional<PropertyUnit> findByIdAndPropertyClientUserId(Long id, Long userId);
}
