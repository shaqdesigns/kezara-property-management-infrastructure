package com.kezara.platform.repo;

import com.kezara.platform.domain.CleaningBooking;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CleaningBookingRepository extends JpaRepository<CleaningBooking, Long> {
    boolean existsByReference(String reference);

    @EntityGraph(attributePaths = {"service", "unit", "unit.property", "bookedBy", "cleaner"})
    List<CleaningBooking> findAllByOrderByScheduledDateDescCreatedAtDesc();

    @EntityGraph(attributePaths = {"service", "unit", "unit.property", "bookedBy", "cleaner"})
    List<CleaningBooking> findByBookedByIdOrderByScheduledDateDescCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"service", "unit", "unit.property", "bookedBy", "cleaner"})
    Optional<CleaningBooking> findByIdAndBookedById(Long id, Long userId);
}
