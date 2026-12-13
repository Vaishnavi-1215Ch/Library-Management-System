package com.college.library.controller;

import java.util.List;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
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

@WebMvcTest(AdminManagementController.class)
@Import({SecurityConfiguration.class, PasswordEncoderConfig.class, WebModelAdvice.class, PageExceptionHandler.class})
class AdminManagementControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void adminCanCreateAnotherAdmin() throws Exception {
        mockMvc.perform(post("/admin/admins")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("fullName", "New Admin")
                        .param("email", "new-admin@example.com")
                        .param("password", "private-test-password")
                        .param("confirmPassword", "private-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/admins"));

        verify(userService).createAdmin(
                "New Admin", "new-admin@example.com", "private-test-password");
    }

    @Test
    void studentCannotCreateAdmin() throws Exception {
        mockMvc.perform(post("/admin/admins")
                        .with(user("student@example.com").roles("MEMBER"))
                        .with(csrf())
                        .param("fullName", "Injected Admin")
                        .param("email", "injected-admin@example.com")
                        .param("password", "private-test-password")
                        .param("confirmPassword", "private-test-password"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    void librarianCannotAccessAdminManagement() throws Exception {
        mockMvc.perform(get("/admin/admins").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    void unauthenticatedVisitorCannotAccessAdminManagement() throws Exception {
        mockMvc.perform(get("/admin/admins"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        mockMvc.perform(post("/admin/admins")
                        .with(csrf())
                        .param("fullName", "Injected Admin")
                        .param("email", "injected-admin@example.com")
                        .param("password", "private-test-password")
                        .param("confirmPassword", "private-test-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));

        verifyNoInteractions(userService);
    }

    @Test
    void duplicateEmailIsShownAsAnErrorAndPasswordsAreNotRedisplayed() throws Exception {
        when(userService.listAdmins()).thenReturn(List.of());
        when(userService.createAdmin("Admin", "existing@example.com", "private-test-password"))
                .thenThrow(new IllegalStateException("A user with this email already exists."));

        mockMvc.perform(post("/admin/admins")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("fullName", "Admin")
                        .param("email", "existing@example.com")
                        .param("password", "private-test-password")
                        .param("confirmPassword", "private-test-password"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/admins"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "A user with this email already exists.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("private-test-password"))));
    }

    @Test
    void mismatchedPasswordsAreRejected() throws Exception {
        when(userService.listAdmins()).thenReturn(List.of());

        mockMvc.perform(post("/admin/admins")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("fullName", "Admin")
                        .param("email", "new-admin@example.com")
                        .param("password", "private-test-password")
                        .param("confirmPassword", "different-test-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Passwords do not match.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("private-test-password"))));

        verify(userService, org.mockito.Mockito.never())
                .createAdmin("Admin", "new-admin@example.com", "private-test-password");
    }

    @Test
    void adminListShowsAccountStatusWithoutRenderingPasswordHashes() throws Exception {
        User activeAdmin = admin(10L, "active@example.com", true, "never-render-this-hash");
        User inactiveAdmin = admin(11L, "inactive@example.com", false, "another-secret-hash");
        when(userService.listAdmins()).thenReturn(List.of(activeAdmin, inactiveAdmin));

        mockMvc.perform(get("/admin/admins").with(user("current@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/admins"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("active@example.com")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("inactive@example.com")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Active")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Inactive")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("never-render-this-hash"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("another-secret-hash"))));
    }

    @Test
    void activeAdminCanOpenPasswordResetPage() throws Exception {
        when(userService.getAdminForPasswordReset(10L, "current@example.com"))
                .thenReturn(admin(10L, "target@example.com", true, "never-render-this-hash"));

        mockMvc.perform(get("/admin/admins/10/password")
                        .with(user("current@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/reset-password"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("target@example.com")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("never-render-this-hash"))));
    }

    @Test
    void adminCanResetAnotherAdminPassword() throws Exception {
        when(userService.resetAdminPassword(
                10L, "current@example.com", "Strong-Admin-Pass-2026!"))
                .thenReturn(admin(10L, "target@example.com", true, "new-bcrypt-hash"));

        mockMvc.perform(post("/admin/admins/10/password")
                        .with(user("current@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("password", "Strong-Admin-Pass-2026!")
                        .param("confirmPassword", "Strong-Admin-Pass-2026!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/admins"));

        verify(userService).resetAdminPassword(
                10L, "current@example.com", "Strong-Admin-Pass-2026!");
    }

    @Test
    void studentAndUnauthenticatedVisitorCannotAccessPasswordReset() throws Exception {
        mockMvc.perform(get("/admin/admins/10/password")
                        .with(user("student@example.com").roles("MEMBER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/admins/10/password")
                        .with(user("student@example.com").roles("MEMBER"))
                        .with(csrf())
                        .param("password", "Strong-Admin-Pass-2026!")
                        .param("confirmPassword", "Strong-Admin-Pass-2026!"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/admins/10/password"))
                .andExpect(status().is3xxRedirection());

        verifyNoInteractions(userService);
    }

    @Test
    void passwordResetRequiresCsrf() throws Exception {
        mockMvc.perform(post("/admin/admins/10/password")
                        .with(user("current@example.com").roles("ADMIN"))
                        .param("password", "Strong-Admin-Pass-2026!")
                        .param("confirmPassword", "Strong-Admin-Pass-2026!"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    void passwordResetRejectsMismatchAndWeakPasswordWithoutCallingService() throws Exception {
        when(userService.getAdminForPasswordReset(10L, "current@example.com"))
                .thenReturn(admin(10L, "target@example.com", true, "never-render-this-hash"));

        mockMvc.perform(post("/admin/admins/10/password")
                        .with(user("current@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("password", "Strong-Admin-Pass-2026!")
                        .param("confirmPassword", "Different-Admin-Pass-2026!"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Passwords do not match.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Strong-Admin-Pass-2026!"))));

        mockMvc.perform(post("/admin/admins/10/password")
                        .with(user("current@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("password", "weakpassword")
                        .param("confirmPassword", "weakpassword"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Use uppercase and lowercase letters, a number, and a special character.")));

        verify(userService, org.mockito.Mockito.never())
                .resetAdminPassword(10L, "current@example.com", "Strong-Admin-Pass-2026!");
    }

    private static User admin(Long id, String email, boolean active, String passwordHash) {
        User user = new User();
        user.setId(id);
        user.setFullName("Library Admin");
        user.setEmail(email);
        user.setPassword(passwordHash);
        user.setRole(UserRole.ADMIN);
        user.setActive(active);
        return user;
    }
}
