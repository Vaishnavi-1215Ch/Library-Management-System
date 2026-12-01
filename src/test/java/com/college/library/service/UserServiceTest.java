package com.college.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    @Test
    void registrationCreatesActiveMemberAndStoresEncodedPassword() {
        User request = new User();
        request.setFullName("  Sample Member  ");
        request.setEmail("MEMBER@example.com");
        request.setPassword("test-password");
        request.setRole(UserRole.ADMIN);
        request.setActive(false);

        when(userRepository.existsByEmail("member@example.com")).thenReturn(false);
        when(passwordEncoder.encode("test-password")).thenReturn("encoded-value");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User registered = userService.registerUser(request);

        assertEquals(UserRole.MEMBER, registered.getRole());
        assertTrue(registered.isActive());
        assertEquals("member@example.com", registered.getEmail());
        assertEquals("encoded-value", registered.getPassword());
        assertEquals("Sample Member", registered.getFullName());
        verify(passwordEncoder).encode("test-password");
    }

    @Test
    void registrationUsesAOneWayBcryptHash() {
        PasswordEncoder bcrypt = new BCryptPasswordEncoder();
        UserService bcryptService = new UserService(userRepository, bcrypt);
        User request = new User();
        request.setFullName("Member");
        request.setEmail("member@example.com");
        request.setPassword("private-test-password");
        when(userRepository.existsByEmail("member@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User registered = bcryptService.registerUser(request);

        assertNotEquals("private-test-password", registered.getPassword());
        assertTrue(bcrypt.matches("private-test-password", registered.getPassword()));
    }

    @Test
    void duplicateEmailRegistrationIsRejectedBeforePasswordEncoding() {
        User request = new User();
        request.setFullName("Member");
        request.setEmail("member@example.com");
        request.setPassword("test-password");
        when(userRepository.existsByEmail("member@example.com")).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> userService.registerUser(request));

        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any(String.class));
    }

    @Test
    void profileUpdateCannotChangeRoleOrActiveStatus() {
        User existing = new User();
        existing.setId(8L);
        existing.setFullName("Before");
        existing.setEmail("member@example.com");
        existing.setRole(UserRole.ADMIN);
        existing.setActive(false);
        User update = new User();
        update.setFullName("After");
        update.setEmail("member@example.com");
        update.setRole(UserRole.MEMBER);
        update.setActive(true);
        when(userRepository.findById(8L)).thenReturn(java.util.Optional.of(existing));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User updated = userService.updateUser(8L, update);

        assertEquals("After", updated.getFullName());
        assertEquals(UserRole.ADMIN, updated.getRole());
        assertFalse(updated.isActive());
    }
}
