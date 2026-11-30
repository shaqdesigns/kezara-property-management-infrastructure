package com.kezara.platform.repo;

import com.kezara.platform.domain.Enums.LeadStatus;
import com.kezara.platform.domain.Lead;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;

public interface LeadRepository extends JpaRepository<Lead, Long>, JpaSpecificationExecutor<Lead> {

    /** Overridden only to fetch the assignee in the same query (avoids one extra query per row). */
    @Override
    @EntityGraph(attributePaths = "assignedTo")
    Page<Lead> findAll(Specification<Lead> spec, Pageable pageable);

    boolean existsByReference(String reference);

    long countByStatus(LeadStatus status);

    long countByCreatedAtAfter(Instant since);
}
