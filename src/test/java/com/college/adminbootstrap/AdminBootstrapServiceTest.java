package com.college.adminbootstrap;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.college.library.entity.UserRole;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private Connection connection;

    @Mock
    private PreparedStatement statement;

    private PasswordEncoder passwordEncoder;
    private AdminBootstrapService service;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        service = new AdminBootstrapService(jdbcTemplate, passwordEncoder);
    }

    @Test
    void insertsOnlyUsersColumnsAndStoresBcryptHash() throws Exception {
        char[] password = "a-strong-admin-password".toCharArray();
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `users` WHERE `role` = ?", Integer.class, UserRole.ADMIN.name()))
                .thenReturn(0);
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `users` WHERE `email` = ?", Integer.class, "admin@example.com"))
                .thenReturn(0);
        when(jdbcTemplate.update(any(PreparedStatementCreator.class))).thenReturn(1);
        when(connection.prepareStatement(any(String.class))).thenReturn(statement);

        service.createAdmin(" Library Admin ", "ADMIN@example.com ", password);

        ArgumentCaptor<PreparedStatementCreator> creator = ArgumentCaptor.forClass(PreparedStatementCreator.class);
        verify(jdbcTemplate).update(creator.capture());
        creator.getValue().createPreparedStatement(connection);

        verify(connection).prepareStatement(
                "INSERT INTO `users` (`full_name`, `email`, `password`, `role`, `active`, `created_at`) "
                        + "VALUES (?, ?, ?, ?, ?, ?)");
        verify(statement).setString(1, "Library Admin");
        verify(statement).setString(2, "admin@example.com");
        verify(statement).setString(4, "ADMIN");
        verify(statement).setBoolean(5, true);
        verify(statement).setTimestamp(eq(6), any(Timestamp.class));

        ArgumentCaptor<String> passwordHash = ArgumentCaptor.forClass(String.class);
        verify(statement).setString(eq(3), passwordHash.capture());
        assertTrue(passwordEncoder.matches(new String(password), passwordHash.getValue()));
    }

    @Test
    void refusesWhenAdminAlreadyExists() {
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `users` WHERE `role` = ?", Integer.class, UserRole.ADMIN.name()))
                .thenReturn(1);

        assertThrows(IllegalStateException.class, () -> service.createAdmin(
                "Library Admin", "admin@example.com", "a-strong-admin-password".toCharArray()));

        verify(jdbcTemplate, never()).update(any(PreparedStatementCreator.class));
    }

    @Test
    void refusesWhenEmailIsAlreadyUsed() {
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `users` WHERE `role` = ?", Integer.class, UserRole.ADMIN.name()))
                .thenReturn(0);
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `users` WHERE `email` = ?", Integer.class, "member@example.com"))
                .thenReturn(1);

        assertThrows(IllegalStateException.class, () -> service.createAdmin(
                "Library Admin", "member@example.com", "a-strong-admin-password".toCharArray()));

        verify(jdbcTemplate, never()).update(any(PreparedStatementCreator.class));
    }

    @Test
    void propagatesJdbcFailureWithoutReportingSuccess() {
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `users` WHERE `role` = ?", Integer.class, UserRole.ADMIN.name()))
                .thenReturn(0);
        when(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `users` WHERE `email` = ?", Integer.class, "admin@example.com"))
                .thenReturn(0);
        when(jdbcTemplate.update(any(PreparedStatementCreator.class)))
                .thenThrow(new DataAccessResourceFailureException("Database unavailable."));

        assertThrows(DataAccessResourceFailureException.class, () -> service.createAdmin(
                "Library Admin", "admin@example.com", "a-strong-admin-password".toCharArray()));
    }
}
