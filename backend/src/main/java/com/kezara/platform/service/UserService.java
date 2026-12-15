package com.kezara.platform.service;

import com.kezara.platform.domain.Enums.Role;
import com.kezara.platform.domain.User;
import com.kezara.platform.dto.Dtos.UserCreate;
import com.kezara.platform.dto.Dtos.UserView;
import com.kezara.platform.repo.UserRepository;
import com.kezara.platform.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    public UserService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional
    public UserView create(UserCreate in) {
        String email = in.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "A user with that email already exists");
        }
        User u = new User();
        u.setFullName(in.fullName().trim());
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(in.password()));
        u.setRole(in.role());
        return UserView.from(users.save(u));
    }

    @Transactional(readOnly = true)
    public List<UserView> listActive() {
        return users.findByActiveTrueAndRoleInOrderByFullNameAsc(List.of(Role.ADMIN, Role.STAFF))
                .stream().map(UserView::from).toList();
    }
}
