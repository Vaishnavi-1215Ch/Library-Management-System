package com.college.library.config;

import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.ObjectPostProcessor;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

import com.college.library.entity.User;
import com.college.library.repository.UserRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

    @Bean
    public UserDetailsService userDetailsService(UserRepository userRepository) {
        return email -> {
            String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
            User user = userRepository.findByEmail(normalizedEmail)
                    .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password."));
            return org.springframework.security.core.userdetails.User
                    .withUsername(user.getEmail())
                    .password(user.getPassword())
                    .roles(user.getRole().name())
                    .disabled(!user.isActive())
                    .build();
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, "/books/new", "/books/*/edit")
                        .hasAnyRole("ADMIN", "LIBRARIAN")
                        .requestMatchers(HttpMethod.POST, "/books", "/books/*/edit", "/books/*/delete")
                        .hasAnyRole("ADMIN", "LIBRARIAN")
                        .requestMatchers("/admin/**")
                        .hasRole("ADMIN")
                        .requestMatchers("/", "/login", "/login/admin", "/login/student",
                                "/register", "/books", "/books/search", "/books/*")
                        .permitAll()
                        .requestMatchers("/css/**", "/js/**")
                        .permitAll()
                        .anyRequest()
                        .authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler((request, response, authentication) -> {
                            String loginPath = loginPath(request.getRequestURI(), request.getContextPath());
                            String loginType = loginTypeForPath(loginPath);
                            if (isRoleMismatch(loginType, authentication)) {
                                org.springframework.security.core.context.SecurityContextHolder.clearContext();
                                if (request.getSession(false) != null) {
                                    request.getSession(false).invalidate();
                                }
                                response.sendRedirect(request.getContextPath()
                                        + loginPath + "?roleError");
                                return;
                            }
                            response.sendRedirect(request.getContextPath() + "/dashboard");
                        })
                        .failureHandler(loginFailureHandler())
                        .withObjectPostProcessor(new ObjectPostProcessor<UsernamePasswordAuthenticationFilter>() {
                            @Override
                            public <O extends UsernamePasswordAuthenticationFilter> O postProcess(O filter) {
                                filter.setRequiresAuthenticationRequestMatcher(new OrRequestMatcher(
                                        new AntPathRequestMatcher("/login", "POST"),
                                        new AntPathRequestMatcher("/login/admin", "POST"),
                                        new AntPathRequestMatcher("/login/student", "POST")));
                                return filter;
                            }
                        })
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll()
                );
        return http.build();
    }

    private static boolean isRoleMismatch(String loginType, Authentication authentication) {
        if ("admin".equals(loginType)) {
            return !authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        if ("student".equals(loginType)) {
            return !authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_MEMBER"));
        }
        return false;
    }

    private static AuthenticationFailureHandler loginFailureHandler() {
        return (request, response, exception) -> {
            String loginPage = loginPath(request.getRequestURI(), request.getContextPath());
            String reason = exception instanceof DisabledException ? "inactive" : "error";
            response.sendRedirect(request.getContextPath() + loginPage + "?" + reason);
        };
    }

    private static String loginPath(String requestUri, String contextPath) {
        return requestUri.substring(contextPath.length());
    }

    private static String loginTypeForPath(String path) {
        return switch (path) {
            case "/login/admin" -> "admin";
            case "/login/student" -> "student";
            default -> null;
        };
    }
}
