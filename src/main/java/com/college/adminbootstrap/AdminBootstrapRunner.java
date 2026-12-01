package com.college.adminbootstrap;

import java.io.Console;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;

import javax.sql.DataSource;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

class AdminBootstrapRunner implements ApplicationRunner {

    private static final String LOCK_NAME = "library_management_admin_bootstrap";
    private static final String USERS_SCHEMA_CHECK_SQL = """
            SELECT `id`, `active`, `created_at`, `email`, `full_name`, `password`, `phone`, `role`
            FROM `users`
            WHERE 1 = 0
            """;

    private final DataSource dataSource;
    private final AdminBootstrapService adminBootstrapService;

    AdminBootstrapRunner(DataSource dataSource, AdminBootstrapService adminBootstrapService) {
        this.dataSource = dataSource;
        this.adminBootstrapService = adminBootstrapService;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            acquireLock(connection);
            try {
                validateUsersTable(connection);
                promptAndCreate();
            } finally {
                releaseLock(connection);
            }
        }
    }

    private static void validateUsersTable(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(USERS_SCHEMA_CHECK_SQL);
                ResultSet ignored = statement.executeQuery()) {
        }
    }

    private void promptAndCreate() {
        Console console = System.console();
        if (console == null) {
            throw new IllegalStateException("A console is required; run this command in an interactive terminal.");
        }

        String fullName = console.readLine("ADMIN full name: ");
        String email = console.readLine("ADMIN email: ");
        if (fullName == null || email == null) {
            throw new IllegalStateException("Input ended before account details were provided.");
        }

        char[] password = console.readPassword("ADMIN password (at least 12 characters): ");
        if (password == null) {
            throw new IllegalStateException("Input ended before the ADMIN password was provided.");
        }
        char[] confirmation = null;
        try {
            confirmation = console.readPassword("Confirm ADMIN password: ");
            if (confirmation == null || !Arrays.equals(password, confirmation)) {
                throw new IllegalArgumentException("The password confirmation did not match.");
            }
            adminBootstrapService.createAdmin(fullName, email, password);
            console.printf("ADMIN account created for %s.%n", email.trim());
        } finally {
            Arrays.fill(password, '\0');
            if (confirmation != null) {
                Arrays.fill(confirmation, '\0');
            }
        }
    }

    private static void acquireLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT GET_LOCK(?, 0)")) {
            statement.setString(1, LOCK_NAME);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || result.getInt(1) != 1 || result.wasNull()) {
                    throw new IllegalStateException("Another ADMIN bootstrap is running; no account was created.");
                }
            }
        }
    }

    private static void releaseLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            statement.setString(1, LOCK_NAME);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || result.getInt(1) != 1 || result.wasNull()) {
                    throw new IllegalStateException("The ADMIN bootstrap database lock could not be released.");
                }
            }
        }
    }
}
