package com.college.library.controller;

import java.util.List;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.college.library.config.PasswordEncoderConfig;
import com.college.library.config.SecurityConfiguration;
import com.college.library.entity.ReservationStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.repository.UserRepository;
import com.college.library.service.BookService;
import com.college.library.service.FineService;
import com.college.library.service.IssueRecordService;
import com.college.library.service.ReservationService;
import com.college.library.service.UserService;

@WebMvcTest(HomeController.class)
@Import({SecurityConfiguration.class, PasswordEncoderConfig.class, WebModelAdvice.class, PageExceptionHandler.class})
class HomeControllerViewTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private IssueRecordService issueRecordService;

    @MockitoBean
    private FineService fineService;

    @MockitoBean
    private ReservationService reservationService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void homeOffersSeparateAdminAndStudentLoginOptions() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("home"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Admin Login")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Student Login")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/login/admin\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/login/student\"")));
    }

    @Test
    void rendersAdminDashboardWithDataBackedStatistics() throws Exception {
        when(userService.getUserByEmail("admin@example.com")).thenReturn(createUser(UserRole.ADMIN));
        when(issueRecordService.findOverdueRecords()).thenReturn(List.of());
        when(issueRecordService.listIssueRecords()).thenReturn(List.of());
        when(fineService.findAllFines()).thenReturn(List.of());
        when(bookService.listBooks()).thenReturn(List.of());
        when(userService.listUsers()).thenReturn(List.of());

        mockMvc.perform(get("/dashboard").with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Fine statistics")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Total users")));
    }

    @Test
    void rendersLibrarianOperationsAndEmptyStates() throws Exception {
        when(userService.getUserByEmail("librarian@example.com")).thenReturn(createUser(UserRole.LIBRARIAN));
        when(issueRecordService.findOverdueRecords()).thenReturn(List.of());
        when(issueRecordService.listIssueRecords()).thenReturn(List.of());
        when(bookService.listBooks()).thenReturn(List.of());
        when(reservationService.findReservationsByStatus(ReservationStatus.PENDING)).thenReturn(List.of());

        mockMvc.perform(get("/dashboard").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Pending reservations")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("No pending reservations.")));
    }

    @Test
    void rendersOnlyTheMemberProfileAndPersonalEmptyStates() throws Exception {
        User member = createUser(UserRole.MEMBER);
        member.setId(42L);
        member.setPassword("must-not-be-rendered");
        when(userService.getUserByEmail("member@example.com")).thenReturn(member);
        when(issueRecordService.findOverdueRecordsByUser(42L)).thenReturn(List.of());
        when(issueRecordService.findRecordsByUser(42L)).thenReturn(List.of());
        when(fineService.findUnpaidFinesByUser(42L)).thenReturn(List.of());
        when(reservationService.findReservationsByUser(42L)).thenReturn(List.of());

        mockMvc.perform(get("/dashboard").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Your borrowed books")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("You have no reservations.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("must-not-be-rendered"))));
    }

    private User createUser(UserRole role) {
        User user = new User();
        user.setFullName("Test Reader");
        user.setEmail(role.name().toLowerCase() + "@example.com");
        user.setRole(role);
        user.setActive(true);
        return user;
    }
}
