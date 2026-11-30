package com.kezara.platform.repo;

import com.kezara.platform.domain.SiteUpdate;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SiteUpdateRepository extends JpaRepository<SiteUpdate, Long> {
    @EntityGraph(attributePaths = {"stage", "author"})
    List<SiteUpdate> findByProjectIdOrderByCreatedAtDesc(Long projectId);
}
