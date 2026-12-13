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
import org.springframework.security.access.AccessDeniedException;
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
    void createAdminAssignsAdminRoleAndStoresBcryptHash() {
        PasswordEncoder bcrypt = new BCryptPasswordEncoder();
        UserService bcryptService = new UserService(userRepository, bcrypt);
        when(userRepository.existsByEmail("admin@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User admin = bcryptService.createAdmin("  Library Admin  ", "ADMIN@example.com", "private-test-password");

        assertEquals(UserRole.ADMIN, admin.getRole());
        assertTrue(admin.isActive());
        assertEquals("Library Admin", admin.getFullName());
        assertEquals("admin@example.com", admin.getEmail());
        assertNotEquals("private-test-password", admin.getPassword());
        assertTrue(bcrypt.matches("private-test-password", admin.getPassword()));
    }

    @Test
    void duplicateAdminEmailIsRejectedBeforePasswordEncoding() {
        when(userRepository.existsByEmail("admin@example.com")).thenReturn(true);

        assertThrows(IllegalStateException.class,
                () -> userService.createAdmin("Admin", "ADMIN@example.com", "test-password"));

        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any(String.class));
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

    @Test
    void lastActiveAdminCannotBeDeactivated() {
        User admin = new User();
        admin.setId(5L);
        admin.setEmail("last-admin@example.com");
        admin.setRole(UserRole.ADMIN);
        admin.setActive(true);
        when(userRepository.findActiveByRoleForUpdate(UserRole.ADMIN)).thenReturn(java.util.List.of(admin));
        when(userRepository.findById(5L)).thenReturn(java.util.Optional.of(admin));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> userService.deactivateAdmin(5L, "other-admin@example.com"));

        assertEquals("The last active admin account cannot be deactivated.", exception.getMessage());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void adminCannotDeactivateTheirOwnAccount() {
        User admin = new User();
        admin.setId(5L);
        admin.setEmail("current-admin@example.com");
        admin.setRole(UserRole.ADMIN);
        admin.setActive(true);
        when(userRepository.findActiveByRoleForUpdate(UserRole.ADMIN)).thenReturn(java.util.List.of(admin));
        when(userRepository.findById(5L)).thenReturn(java.util.Optional.of(admin));

        assertThrows(IllegalStateException.class,
                () -> userService.deactivateAdmin(5L, "CURRENT-ADMIN@example.com"));

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void genericUserDeactivationCannotBeUsedForAdminAccounts() {
        User admin = new User();
        admin.setId(5L);
        admin.setRole(UserRole.ADMIN);
        admin.setActive(true);
        when(userRepository.findById(5L)).thenReturn(java.util.Optional.of(admin));

        assertThrows(IllegalStateException.class, () -> userService.deactivateUser(5L));

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void resetAdminPasswordStoresBcryptAndPreservesAccountDetails() {
        PasswordEncoder bcrypt = new BCryptPasswordEncoder();
        UserService bcryptService = new UserService(userRepository, bcrypt);
        User actor = new User();
        actor.setEmail("current-admin@example.com");
        actor.setRole(UserRole.ADMIN);
        actor.setActive(true);
        User target = new User();
        target.setId(19L);
        target.setFullName("Target Admin");
        target.setEmail("target-admin@example.com");
        target.setRole(UserRole.ADMIN);
        target.setActive(false);
        target.setPassword("old-hash");
        when(userRepository.findByEmail("current-admin@example.com")).thenReturn(java.util.Optional.of(actor));
        when(userRepository.findById(19L)).thenReturn(java.util.Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User updated = bcryptService.resetAdminPassword(
                19L, "CURRENT-ADMIN@example.com", "Strong-Admin-Pass-2026!");

        assertTrue(bcrypt.matches("Strong-Admin-Pass-2026!", updated.getPassword()));
        assertNotEquals("Strong-Admin-Pass-2026!", updated.getPassword());
        assertEquals("Target Admin", updated.getFullName());
        assertEquals("target-admin@example.com", updated.getEmail());
        assertEquals(UserRole.ADMIN, updated.getRole());
        assertFalse(updated.isActive());
    }

    @Test
    void resetAdminPasswordRejectsNonAdminTarget() {
        User actor = new User();
        actor.setEmail("current-admin@example.com");
        actor.setRole(UserRole.ADMIN);
        actor.setActive(true);
        User member = new User();
        member.setId(20L);
        member.setRole(UserRole.MEMBER);
        when(userRepository.findByEmail("current-admin@example.com")).thenReturn(java.util.Optional.of(actor));
        when(userRepository.findById(20L)).thenReturn(java.util.Optional.of(member));

        assertThrows(AccessDeniedException.class, () -> userService.resetAdminPassword(
                20L, "current-admin@example.com", "Strong-Admin-Pass-2026!"));

        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any(String.class));
    }

    @Test
    void inactiveAdminCannotResetPasswordsEvenWithAnAuthenticatedSession() {
        User actor = new User();
        actor.setEmail("inactive-admin@example.com");
        actor.setRole(UserRole.ADMIN);
        actor.setActive(false);
        when(userRepository.findByEmail("inactive-admin@example.com")).thenReturn(java.util.Optional.of(actor));

        assertThrows(AccessDeniedException.class, () -> userService.resetAdminPassword(
                20L, "inactive-admin@example.com", "Strong-Admin-Pass-2026!"));

        verify(userRepository, never()).findById(any(Long.class));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void resetAdminPasswordRejectsWeakPasswordBeforeSaving() {
        User actor = new User();
        actor.setEmail("current-admin@example.com");
        actor.setRole(UserRole.ADMIN);
        actor.setActive(true);
        User target = new User();
        target.setId(19L);
        target.setRole(UserRole.ADMIN);
        when(userRepository.findByEmail("current-admin@example.com")).thenReturn(java.util.Optional.of(actor));
        when(userRepository.findById(19L)).thenReturn(java.util.Optional.of(target));

        assertThrows(IllegalArgumentException.class,
                () -> userService.resetAdminPassword(19L, "current-admin@example.com", "weakpassword"));

        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any(String.class));
    }
}
