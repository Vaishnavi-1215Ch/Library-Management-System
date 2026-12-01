package com.college.library.controller.view;

import java.time.LocalDateTime;

import com.college.library.entity.User;

public record UserView(
        Long id,
        String fullName,
        String email,
        String phone,
        String role,
        boolean active,
        LocalDateTime createdAt
) {

    public static UserView from(User user) {
        return new UserView(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole().name(),
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
