package com.college.library.controller;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
import org.springframework.test.web.servlet.MvcResult;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.college.library.config.PasswordEncoderConfig;
import com.college.library.config.SecurityConfiguration;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.UserRepository;
import com.college.library.service.UserService;

@WebMvcTest(UserController.class)
@Import({SecurityConfiguration.class, PasswordEncoderConfig.class, WebModelAdvice.class, PageExceptionHandler.class})
class UserControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void memberCannotViewAnotherUsersDetails() throws Exception {
        when(userService.getUserById(12L)).thenReturn(makeUser(12L, "owner@example.com"));

        mockMvc.perform(get("/users/12").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userRepository);
    }

    @Test
    void ownUserResponseDoesNotIncludePassword() throws Exception {
        when(userService.getUserById(12L)).thenReturn(makeUser(12L, "member@example.com"));

        mockMvc.perform(get("/users/12").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(view().name("users/detail"))
                .andExpect(model().attributeDoesNotExist("password"));
    }

    @Test
    void memberCanOpenOnlyTheirOwnProfileForm() throws Exception {
        when(userService.getUserById(12L)).thenReturn(makeUser(12L, "member@example.com"));

        mockMvc.perform(get("/users/12/edit").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(view().name("users/form"));
    }

    @Test
    void memberCannotUpdateAnotherUsersProfile() throws Exception {
        when(userService.getUserById(12L)).thenReturn(makeUser(12L, "owner@example.com"));

        mockMvc.perform(post("/users/12/edit")
                        .with(user("member@example.com").roles("MEMBER"))
                        .with(csrf())
                        .param("fullName", "Changed")
                        .param("email", "owner@example.com"))
                .andExpect(status().isForbidden());

        verify(userService, never()).updateUser(any(Long.class), any(User.class));
    }

    @Test
    void submittedRoleFieldIsIgnoredByMemberProfileForm() throws Exception {
        User current = makeUser(12L, "member@example.com");
        when(userService.getUserById(12L)).thenReturn(current);
        when(userService.updateUser(eq(12L), any(User.class))).thenReturn(current);

        MvcResult result = mockMvc.perform(post("/users/12/edit")
                        .with(user("member@example.com").roles("MEMBER"))
                        .with(csrf())
                        .param("fullName", "Updated Member")
                        .param("email", "member@example.com")
                        .param("role", "ADMIN")
                        .param("active", "false"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        assertEquals("/users/12", result.getResponse().getRedirectedUrl());
        org.mockito.ArgumentCaptor<User> update = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userService).updateUser(eq(12L), update.capture());
        assertEquals(null, update.getValue().getRole());
    }

    @Test
    void adminCanReviewUserList() throws Exception {
        when(userService.listUsers()).thenReturn(List.of(makeUser(12L, "member@example.com")));

        mockMvc.perform(get("/users").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("users/list"));
    }

    private static User makeUser(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setFullName("Member");
        user.setEmail(email);
        user.setPassword("never-render-this-hash");
        user.setRole(UserRole.MEMBER);
        user.setActive(true);
        user.setCreatedAt(LocalDateTime.now());
        return user;
    }
}
