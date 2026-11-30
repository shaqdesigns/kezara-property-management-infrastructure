package com.kezara.platform.repo;

import com.kezara.platform.domain.Enums.RequestStatus;
import com.kezara.platform.domain.Enums.Urgency;
import com.kezara.platform.domain.ServiceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServiceRequestRepository
        extends JpaRepository<ServiceRequest, Long>, JpaSpecificationExecutor<ServiceRequest> {

    @Override
    @EntityGraph(attributePaths = "assignedTo")
    Page<ServiceRequest> findAll(Specification<ServiceRequest> spec, Pageable pageable);

    boolean existsByReference(String reference);

    Optional<ServiceRequest> findByReference(String reference);

    long countByStatus(RequestStatus status);

    long countByUrgencyAndStatusIn(Urgency urgency, Collection<RequestStatus> statuses);

    @EntityGraph(attributePaths = {"assignedTo", "unit", "unit.property", "vendor"})
    List<ServiceRequest> findBySubmittedByIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"assignedTo", "unit", "unit.property", "vendor"})
    List<ServiceRequest> findByUnitPropertyClientUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"assignedTo", "unit", "unit.property", "vendor"})
    List<ServiceRequest> findByStatusAndUnitPropertyClientUserIdOrderByCreatedAtDesc(RequestStatus status, Long userId);

    @EntityGraph(attributePaths = {"assignedTo", "unit", "unit.property", "vendor"})
    Optional<ServiceRequest> findByIdAndUnitPropertyClientUserId(Long id, Long userId);

    List<ServiceRequest> findByStatusAndCreatedAtBeforeAndReminderSentAtIsNull(RequestStatus status, Instant cutoff);

    List<ServiceRequest> findByStatusAndCreatedAtBeforeAndEscalatedAtIsNull(RequestStatus status, Instant cutoff);
}
