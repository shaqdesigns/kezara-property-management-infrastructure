package com.kezara.platform.repo;

import com.kezara.platform.domain.ProjectStage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectStageRepository extends JpaRepository<ProjectStage, Long> {
    List<ProjectStage> findByProjectIdOrderBySortOrderAscIdAsc(Long projectId);
}
