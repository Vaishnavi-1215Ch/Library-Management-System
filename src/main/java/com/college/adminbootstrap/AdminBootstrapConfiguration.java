package com.college.adminbootstrap;

import javax.sql.DataSource;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
@Profile("admin-bootstrap")
public class AdminBootstrapConfiguration {

    @Bean
    AdminBootstrapService adminBootstrapService(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        return new AdminBootstrapService(jdbcTemplate, passwordEncoder);
    }

    @Bean
    ApplicationRunner adminBootstrapRunner(DataSource dataSource, AdminBootstrapService adminBootstrapService) {
        return new AdminBootstrapRunner(dataSource, adminBootstrapService);
    }
}
