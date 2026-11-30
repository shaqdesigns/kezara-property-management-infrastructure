package com.kezara.platform.repo;

import com.kezara.platform.domain.BudgetLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BudgetLineRepository extends JpaRepository<BudgetLine, Long> {
    List<BudgetLine> findByProjectIdOrderByIdAsc(Long projectId);
}
