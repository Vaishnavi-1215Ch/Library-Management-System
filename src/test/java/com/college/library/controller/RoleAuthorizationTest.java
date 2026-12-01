package com.college.library.controller;

import java.util.List;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.library.config.PasswordEncoderConfig;
import com.college.library.config.SecurityConfiguration;
import com.college.library.entity.ReservationStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.UserRepository;
import com.college.library.service.FineService;
import com.college.library.service.IssueRecordService;
import com.college.library.service.ReservationService;
import com.college.library.service.UserService;

@WebMvcTest({IssueRecordController.class, FineController.class, ReservationController.class})
@Import({SecurityConfiguration.class, PasswordEncoderConfig.class, WebModelAdvice.class, PageExceptionHandler.class})
class RoleAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IssueRecordService issueRecordService;

    @MockitoBean
    private FineService fineService;

    @MockitoBean
    private ReservationService reservationService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void memberCannotIssueOrReturnBooks() throws Exception {
        mockMvc.perform(post("/issues")
                        .with(user("member@example.com").roles("MEMBER"))
                        .with(csrf())
                        .param("userId", "7")
                        .param("bookId", "9"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/issues/8/return")
                        .with(user("member@example.com").roles("MEMBER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(issueRecordService);
    }

    @Test
    void librarianCanReturnBooks() throws Exception {
        mockMvc.perform(post("/issues/8/return")
                        .with(user("librarian@example.com").roles("LIBRARIAN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/issues"));

        verify(issueRecordService).returnBook(8L);
    }

    @Test
    void adminCanMarkFinePaid() throws Exception {
        mockMvc.perform(post("/fines/11/paid")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/fines"));

        verify(fineService).markFineAsPaid(11L);
    }

    @Test
    void memberCannotUpdateReservationStatus() throws Exception {
        mockMvc.perform(post("/reservations/14/status")
                        .with(user("member@example.com").roles("MEMBER"))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(reservationService);
    }

    @Test
    void adminCanFulfillPendingReservation() throws Exception {
        mockMvc.perform(post("/reservations/14/status")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf())
                        .param("status", "FULFILLED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/reservations"));

        verify(reservationService).updateReservationStatus(14L, ReservationStatus.FULFILLED);
    }

    @Test
    void librarianCanCancelPendingReservation() throws Exception {
        mockMvc.perform(post("/reservations/15/status")
                        .with(user("librarian@example.com").roles("LIBRARIAN"))
                        .with(csrf())
                        .param("status", "CANCELLED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/reservations"));

        verify(reservationService).updateReservationStatus(15L, ReservationStatus.CANCELLED);
    }

    @Test
    void staffCanSeeReservationStatusValidationErrors() throws Exception {
        when(reservationService.listReservations()).thenReturn(List.of());

        mockMvc.perform(post("/reservations/14/status")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("must not be null")));
    }

    @Test
    void staffCanSeeReservationStatusBusinessErrors() throws Exception {
        when(reservationService.listReservations()).thenReturn(List.of());
        doThrow(new IllegalStateException("Only pending reservations can change status."))
                .when(reservationService).updateReservationStatus(14L, ReservationStatus.FULFILLED);

        mockMvc.perform(post("/reservations/14/status")
                        .with(user("librarian@example.com").roles("LIBRARIAN"))
                        .with(csrf())
                        .param("status", "FULFILLED"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Only pending reservations can change status.")));
    }

    @Test
    void memberReservationUsesAuthenticatedMemberRatherThanSubmittedOwner() throws Exception {
        User member = new User();
        member.setId(19L);
        member.setEmail("member@example.com");
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        when(userService.getUserByEmail("member@example.com")).thenReturn(member);

        mockMvc.perform(post("/reservations")
                        .with(user("member@example.com").roles("MEMBER"))
                        .with(csrf())
                        .param("bookId", "27")
                        .param("userId", "999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/reservations"));

        verify(reservationService).reserveBook(19L, 27L);
    }
}
