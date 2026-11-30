package com.kezara.platform.repo;

import com.kezara.platform.domain.CleaningServiceItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServiceCatalogRepository extends JpaRepository<CleaningServiceItem, Long> {
    List<CleaningServiceItem> findByActiveTrueOrderByBasePriceAsc();
    List<CleaningServiceItem> findAllByOrderByBasePriceAsc();
    boolean existsByCodeIgnoreCase(String code);
}
