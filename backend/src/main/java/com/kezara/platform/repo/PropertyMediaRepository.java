package com.kezara.platform.repo;

import com.kezara.platform.domain.PropertyMedia;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PropertyMediaRepository extends JpaRepository<PropertyMedia, Long> {
    @EntityGraph(attributePaths = {"unit"})
    List<PropertyMedia> findByPropertyIdOrderByCreatedAtAsc(Long propertyId);

    @EntityGraph(attributePaths = {"unit"})
    List<PropertyMedia> findByUnitIdOrderByCreatedAtAsc(Long unitId);

    long countByUnitIdAndMediaType(Long unitId, String mediaType);
}
