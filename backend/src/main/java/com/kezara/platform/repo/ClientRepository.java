package com.kezara.platform.repo;

import com.kezara.platform.domain.Client;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClientRepository extends JpaRepository<Client, Long> {
    List<Client> findAllByOrderByFullNameAsc();
    Optional<Client> findByUserId(Long userId);
}
