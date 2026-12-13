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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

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
    void adminLoginPageAndStudentLoginPageAreDistinct() throws Exception {
        mockMvc.perform(get("/login/admin"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/login"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Admin Login")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("action=\"/login/admin\"")));

        mockMvc.perform(get("/login/student"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/login"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Student Login")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("action=\"/login/student\"")));
    }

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
    void adminCanUseAdminPortalAndMemberCanUseStudentPortal() throws Exception {
        when(userRepository.findByEmail("admin@example.com"))
                .thenReturn(Optional.of(loginUser("admin@example.com", "valid-test-password", true, UserRole.ADMIN)));
        mockMvc.perform(post("/login/admin")
                        .with(csrf())
                        .param("email", "admin@example.com")
                        .param("password", "valid-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        when(userRepository.findByEmail("member@example.com"))
                .thenReturn(Optional.of(loginUser("member@example.com", "valid-test-password", true)));
        mockMvc.perform(post("/login/student")
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "valid-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void adminCreatedByUserServiceAuthenticatesThroughSpringSecurity() throws Exception {
        String rawPassword = "new-admin-test-password";
        when(userRepository.existsByEmail("new-admin@example.com")).thenReturn(false);
        when(userRepository.save(org.mockito.ArgumentMatchers.any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        User createdAdmin = new UserService(userRepository, passwordEncoder)
                .createAdmin("New Admin", " NEW-ADMIN@Example.com ", rawPassword);
        when(userRepository.findByEmail("new-admin@example.com"))
                .thenReturn(Optional.of(createdAdmin));

        assertEquals("new-admin@example.com", createdAdmin.getEmail());
        assertEquals(UserRole.ADMIN, createdAdmin.getRole());
        assertTrue(passwordEncoder.matches(rawPassword, createdAdmin.getPassword()));

        MvcResult result = mockMvc.perform(post("/login/admin")
                        .with(csrf())
                        .param("email", "NEW-ADMIN@EXAMPLE.COM")
                        .param("password", rawPassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        assertNotNull(session.getAttribute("SPRING_SECURITY_CONTEXT"));
    }

    @Test
    void librarianCannotSignInThroughStudentPortal() throws Exception {
        when(userRepository.findByEmail("librarian@example.com"))
                .thenReturn(Optional.of(loginUser("librarian@example.com", "valid-test-password", true,
                        UserRole.LIBRARIAN)));

        MvcResult result = mockMvc.perform(post("/login/student")
                        .with(csrf())
                        .param("email", "librarian@example.com")
                        .param("password", "valid-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login/student?roleError"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertTrue(session == null || session.isInvalid());
    }

    @Test
    void memberCannotSignInThroughAdminPortal() throws Exception {
        when(userRepository.findByEmail("member@example.com"))
                .thenReturn(Optional.of(loginUser("member@example.com", "valid-test-password", true)));

        mockMvc.perform(post("/login/admin")
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "valid-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login/admin?roleError"));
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
                        .andExpect(redirectedUrl("/login?inactive"));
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
        return loginUser(email, rawPassword, active, UserRole.MEMBER);
    }

    private User loginUser(String email, String rawPassword, boolean active, UserRole role) {
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setActive(active);
        return user;
    }
}
