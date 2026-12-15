package com.kezara.platform.repo;

import com.kezara.platform.domain.Enums.Role;
import com.kezara.platform.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByActiveTrueOrderByFullNameAsc();

    List<User> findByActiveTrueAndRoleInOrderByFullNameAsc(Collection<Role> roles);
}
