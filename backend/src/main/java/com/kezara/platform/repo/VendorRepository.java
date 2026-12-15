package com.kezara.platform.repo;

import com.kezara.platform.domain.Enums.RequestCategory;
import com.kezara.platform.domain.Vendor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VendorRepository extends JpaRepository<Vendor, Long> {
    List<Vendor> findAllByOrderByFullNameAsc();
    List<Vendor> findByActiveTrueOrderByFullNameAsc();
    List<Vendor> findByTradeOrderByFullNameAsc(RequestCategory trade);
    List<Vendor> findByActiveTrueAndTradeOrderByFullNameAsc(RequestCategory trade);
}
