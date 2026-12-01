package com.college.adminbootstrap;

import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.college.library.entity.UserRole;

public class AdminBootstrapService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final String ADMIN_EXISTS_SQL = "SELECT COUNT(*) FROM `users` WHERE `role` = ?";
    private static final String EMAIL_EXISTS_SQL = "SELECT COUNT(*) FROM `users` WHERE `email` = ?";
    private static final String INSERT_ADMIN_SQL = "INSERT INTO `users` "
            + "(`full_name`, `email`, `password`, `role`, `active`, `created_at`) "
            + "VALUES (?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapService(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void createAdmin(String fullName, String email, char[] rawPassword) {
        String normalizedName = requiredText(fullName, "ADMIN name", 100);
        String normalizedEmail = normalizeEmail(email);
        validatePassword(rawPassword);

        if (count(ADMIN_EXISTS_SQL, UserRole.ADMIN.name()) > 0) {
            throw new IllegalStateException("An ADMIN account already exists; no account was changed.");
        }
        if (count(EMAIL_EXISTS_SQL, normalizedEmail) > 0) {
            throw new IllegalStateException("That email is already in use; no account was changed.");
        }

        String encodedPassword = passwordEncoder.encode(CharBuffer.wrap(rawPassword));
        int inserted = jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(INSERT_ADMIN_SQL);
            statement.setString(1, normalizedName);
            statement.setString(2, normalizedEmail);
            statement.setString(3, encodedPassword);
            statement.setString(4, UserRole.ADMIN.name());
            statement.setBoolean(5, true);
            statement.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now()));
            return statement;
        });
        if (inserted != 1) {
            throw new IllegalStateException("ADMIN account was not inserted; no existing account was changed.");
        }
    }

    private int count(String sql, String value) {
        Integer result = jdbcTemplate.queryForObject(sql, Integer.class, value);
        if (result == null) {
            throw new IllegalStateException("The users table check returned no result.");
        }
        return result;
    }

    private static String normalizeEmail(String email) {
        String normalizedEmail = requiredText(email, "Email", 254).toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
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

    private static void validatePassword(char[] password) {
        if (password == null || password.length < 12) {
            throw new IllegalArgumentException("ADMIN password must be at least 12 characters.");
        }
        int byteLength = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password)).remaining();
        if (byteLength > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("ADMIN password must not exceed 72 UTF-8 bytes.");
        }
    }
}
