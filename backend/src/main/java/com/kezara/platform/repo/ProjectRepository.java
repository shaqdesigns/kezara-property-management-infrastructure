package com.kezara.platform.repo;

import com.kezara.platform.domain.Project;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {
    boolean existsByReference(String reference);
    Optional<Project> findBySourceLeadId(Long sourceLeadId);

    @EntityGraph(attributePaths = {"client", "siteManager"})
    List<Project> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"client", "siteManager"})
    List<Project> findByClientUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"client", "siteManager"})
    Optional<Project> findByIdAndClientUserId(Long id, Long userId);
}
