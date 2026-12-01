package com.college.library.controller;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.college.library.entity.User;

final class ControllerAuthorization {

    private ControllerAuthorization() {
    }

    static boolean isStaff(Authentication authentication) {
        return authentication != null
                && (authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_LIBRARIAN")));
    }

    static void requireSelfOrStaff(User user, Authentication authentication) {
        if (!isStaff(authentication)
                && (authentication == null || !user.getEmail().equalsIgnoreCase(authentication.getName()))) {
            throw new AccessDeniedException("You may only access your own account information.");
        }
    }
}
