package com.kezara.platform.repo;

import com.kezara.platform.domain.ProjectSubcontractor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectSubcontractorRepository extends JpaRepository<ProjectSubcontractor, Long> {
    @EntityGraph(attributePaths = {"vendor"})
    List<ProjectSubcontractor> findByProjectIdOrderByIdAsc(Long projectId);
}
