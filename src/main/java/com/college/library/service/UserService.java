package com.college.library.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.UserRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
public class UserService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User registerUser(User userDetails) {
        if (userDetails == null) {
            throw new IllegalArgumentException("User details are required.");
        }

        String fullName = requiredText(userDetails.getFullName(), "Full name", 100);
        String email = normalizeEmail(userDetails.getEmail());
        String rawPassword = userDetails.getPassword();
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Password is required.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new IllegalStateException("A user with this email already exists.");
        }

        User user = new User();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setPhone(optionalText(userDetails.getPhone(), 20));
        user.setRole(UserRole.MEMBER);
        user.setActive(true);
        user.setCreatedAt(LocalDateTime.now());
        return userRepository.save(user);
    }

    @Transactional
    public User createAdmin(String fullNameValue, String emailValue, String rawPassword) {
        String fullName = requiredText(fullNameValue, "Full name", 100);
        String email = normalizeEmail(emailValue);
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Password is required.");
        }
        if (rawPassword.length() < 8 || rawPassword.length() > 72) {
            throw new IllegalArgumentException("Password must be between 8 and 72 characters.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new IllegalStateException("A user with this email already exists.");
        }

        User admin = new User();
        admin.setFullName(fullName);
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode(rawPassword));
        admin.setRole(UserRole.ADMIN);
        admin.setActive(true);
        admin.setCreatedAt(LocalDateTime.now());
        return userRepository.save(admin);
    }

    @Transactional(readOnly = true)
    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id " + id + "."));
    }

    @Transactional(readOnly = true)
    public User getUserByEmail(String email) {
        return userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new EntityNotFoundException("User not found with email " + email + "."));
    }

    @Transactional
    public User updateUser(Long id, User updatedDetails) {
        if (updatedDetails == null) {
            throw new IllegalArgumentException("Updated user details are required.");
        }

        User user = getUserById(id);
        String email = normalizeEmail(updatedDetails.getEmail());
        if (!email.equals(user.getEmail()) && userRepository.existsByEmail(email)) {
            throw new IllegalStateException("A user with this email already exists.");
        }

        user.setFullName(requiredText(updatedDetails.getFullName(), "Full name", 100));
        user.setEmail(email);
        user.setPhone(optionalText(updatedDetails.getPhone(), 20));

        String rawPassword = updatedDetails.getPassword();
        if (rawPassword != null && !rawPassword.isBlank()) {
            user.setPassword(passwordEncoder.encode(rawPassword));
        }

        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public List<User> listUsers() {
        return userRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<User> listAdmins() {
        return userRepository.findAllByRoleOrderByFullNameAsc(UserRole.ADMIN);
    }

    @Transactional
    public User deactivateUser(Long id) {
        User user = getUserById(id);
        if (user.getRole() == UserRole.ADMIN) {
            throw new IllegalStateException("Admin accounts must be managed through Manage Admins.");
        }
        user.setActive(false);
        return userRepository.save(user);
    }

    @Transactional
    public User deactivateAdmin(Long id, String actingAdminEmail) {
        String normalizedActingEmail = normalizeEmail(actingAdminEmail);
        List<User> activeAdmins = userRepository.findActiveByRoleForUpdate(UserRole.ADMIN);
        User admin = getUserById(id);
        if (admin.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("Only admin accounts can be managed here.");
        }
        if (!admin.isActive()) {
            throw new IllegalStateException("This admin account is already inactive.");
        }
        if (admin.getEmail().equals(normalizedActingEmail)) {
            throw new IllegalStateException("You cannot deactivate your own admin account.");
        }
        if (activeAdmins.size() <= 1) {
            throw new IllegalStateException("The last active admin account cannot be deactivated.");
        }

        admin.setActive(false);
        return userRepository.save(admin);
    }

    @Transactional(readOnly = true)
    public User getAdminForPasswordReset(Long id, String actingAdminEmail) {
        requireActiveAdmin(actingAdminEmail);
        User admin = getUserById(id);
        requireAdminTarget(admin);
        return admin;
    }

    @Transactional
    public User resetAdminPassword(Long id, String actingAdminEmail, String rawPassword) {
        requireActiveAdmin(actingAdminEmail);
        User admin = getUserById(id);
        requireAdminTarget(admin);
        validateAdminPassword(rawPassword);

        admin.setPassword(passwordEncoder.encode(rawPassword));
        return userRepository.save(admin);
    }

    private void requireActiveAdmin(String email) {
        User actor = userRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new AccessDeniedException("An active admin account is required."));
        if (actor.getRole() != UserRole.ADMIN || !actor.isActive()) {
            throw new AccessDeniedException("An active admin account is required.");
        }
    }

    private static void requireAdminTarget(User user) {
        if (user.getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Only admin account passwords can be reset here.");
        }
    }

    private static void validateAdminPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < 12
                || !rawPassword.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).+$")) {
            throw new IllegalArgumentException(
                    "Password must be at least 12 characters and include uppercase and lowercase letters, "
                            + "a number, and a special character.");
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must not exceed 72 UTF-8 bytes.");
        }
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.length() > 254 || !EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
            throw new IllegalArgumentException("Email address is invalid.");
        }
        return normalizedEmail;
    }

    private static String requiredText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }
        String normalizedValue = value.trim();
        if (normalizedValue.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " must not exceed " + maxLength + " characters.");
        }
        return normalizedValue;
    }

    private static String optionalText(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalizedValue = value.trim();
        if (normalizedValue.length() > maxLength) {
            throw new IllegalArgumentException("Optional text must not exceed " + maxLength + " characters.");
        }
        return normalizedValue;
    }
}
