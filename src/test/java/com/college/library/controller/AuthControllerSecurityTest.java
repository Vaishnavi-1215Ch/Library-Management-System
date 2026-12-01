package com.college.library.controller;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.library.config.PasswordEncoderConfig;
import com.college.library.config.SecurityConfiguration;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.UserRepository;
import com.college.library.service.UserService;

@WebMvcTest(AuthController.class)
@Import({SecurityConfiguration.class, PasswordEncoderConfig.class, WebModelAdvice.class, PageExceptionHandler.class})
class AuthControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void validRegistrationRedirectsWithoutReturningPassword() throws Exception {
        String password = "safe-test-password";
        MvcResult result = mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "New Member")
                        .param("email", "new-member@example.com")
                        .param("password", password)
                        .param("phone", "555-0101"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"))
                .andReturn();

        assertFalse(result.getResponse().getContentAsString().contains(password));
        org.mockito.ArgumentCaptor<User> savedRequest = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userService).registerUser(savedRequest.capture());
        assertEquals("new-member@example.com", savedRequest.getValue().getEmail());
        assertEquals(password, savedRequest.getValue().getPassword());
    }

    @Test
    void validLoginCreatesAuthenticatedSessionAndRedirectsToDashboard() throws Exception {
        when(userRepository.findByEmail("member@example.com"))
                .thenReturn(Optional.of(loginUser("member@example.com", "valid-test-password", true)));

        MvcResult result = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "valid-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        assertNotNull(session.getAttribute("SPRING_SECURITY_CONTEXT"));
    }

    @Test
    void invalidLoginIsRejectedWithoutAuthenticatedSession() throws Exception {
        when(userRepository.findByEmail("member@example.com"))
                .thenReturn(Optional.of(loginUser("member@example.com", "valid-test-password", true)));

        MvcResult result = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "wrong-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertTrue(session == null || session.getAttribute("SPRING_SECURITY_CONTEXT") == null);
    }

    @Test
    void inactiveAccountCannotLoginEvenWithTheCorrectPassword() throws Exception {
        when(userRepository.findByEmail("member@example.com"))
                .thenReturn(Optional.of(loginUser("member@example.com", "valid-test-password", false)));

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "valid-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void loginRequiresCsrf() throws Exception {
        mockMvc.perform(post("/login")
                        .param("email", "member@example.com")
                        .param("password", "test-password"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userRepository);
    }

    @Test
    void logoutRequiresCsrfAndInvalidatesSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/logout").session(session))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/logout")
                        .session(session)
                        .with(csrf())
                        .with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        assertTrue(session.isInvalid());
    }

    @Test
    void invalidRegistrationDoesNotEchoSubmittedPassword() throws Exception {
        String submittedPassword = "not-for-response-123";
        MvcResult result = mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "New Member")
                        .param("email", "not-an-email")
                        .param("password", submittedPassword))
                .andExpect(status().isOk())
                .andReturn();

        assertFalse(result.getResponse().getContentAsString().contains(submittedPassword));
        verifyNoInteractions(userService);
    }

    private User loginUser(String email, String rawPassword, boolean active) {
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(UserRole.MEMBER);
        user.setActive(active);
        return user;
    }
}
