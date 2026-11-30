package com.kezara.platform.repo;

import com.kezara.platform.domain.Property;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PropertyRepository extends JpaRepository<Property, Long> {
    @EntityGraph(attributePaths = "client")
    List<Property> findAllByOrderByNameAsc();
    List<Property> findByClientIdOrderByNameAsc(Long clientId);
    List<Property> findByClientUserIdOrderByNameAsc(Long userId);
    Optional<Property> findByIdAndClientUserId(Long id, Long userId);
}
