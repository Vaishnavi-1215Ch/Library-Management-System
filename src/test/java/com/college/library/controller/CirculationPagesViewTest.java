package com.college.library.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.college.library.config.PasswordEncoderConfig;
import com.college.library.config.SecurityConfiguration;
import com.college.library.entity.Book;
import com.college.library.entity.Fine;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.Reservation;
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
class CirculationPagesViewTest {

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
    void rendersMemberIssueAndFineRowsWithoutOtherMembers() throws Exception {
        User member = member();
        IssueRecord issue = issue(member);
        when(userService.getUserByEmail("member@example.com")).thenReturn(member);
        when(issueRecordService.findRecordsByUser(17L)).thenReturn(List.of(issue));
        when(fineService.findFinesByUser(17L)).thenReturn(List.of(fine(issue)));

        mockMvc.perform(get("/issues").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A Brief History")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Your loans")));

        mockMvc.perform(get("/fines").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Fine Records")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("View unpaid fines")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/fines/unpaid\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("₹12.50")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Member name"))));
    }

    @Test
    void librarianCanViewUnpaidFines() throws Exception {
        Fine unpaidFine = fine(issue(member()));
        unpaidFine.getIssueRecord().setReturnDate(LocalDate.now());
        List<Fine> unpaidFines = List.of(unpaidFine);
        when(fineService.findUnpaidFines()).thenReturn(unpaidFines);

        mockMvc.perform(get("/fines/unpaid").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("fines/list"))
                .andExpect(model().attribute("fines", unpaidFines))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Unpaid Fines")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("View all fines")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/fines\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Mark paid")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "return confirm('Are you sure you want to mark this fine as paid?')")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("₹12.50")));

        verify(fineService).findUnpaidFines();
    }

    @Test
    void memberCanViewOnlyTheirOwnUnpaidFines() throws Exception {
        User member = member();
        Fine ownUnpaidFine = fine(issue(member));
        List<Fine> ownUnpaidFines = List.of(ownUnpaidFine);
        when(userService.getUserByEmail("member@example.com")).thenReturn(member);
        when(fineService.findUnpaidFinesByUser(17L)).thenReturn(ownUnpaidFines);

        mockMvc.perform(get("/fines/unpaid").with(user("member@example.com").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(view().name("fines/list"))
                .andExpect(model().attribute("fines", ownUnpaidFines))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Unpaid Fines")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("View all fines")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("₹12.50")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Another member's book"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("₹99.99"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Member name"))));

        verify(fineService).findUnpaidFinesByUser(17L);
    }

    @Test
    void showsDifferentEmptyStatesForFineRecordsAndUnpaidFines() throws Exception {
        when(fineService.findAllFines()).thenReturn(List.of());
        when(fineService.findUnpaidFines()).thenReturn(List.of());

        mockMvc.perform(get("/fines").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Fine Records")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "No fine records to display.")));

        mockMvc.perform(get("/fines/unpaid").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Unpaid Fines")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "No unpaid fines to display.")));
    }

    @Test
    void rendersStaffReservationActionsAndOverdueRows() throws Exception {
        User member = member();
        IssueRecord overdueIssue = issue(member);
        overdueIssue.setStatus(IssueStatus.OVERDUE);
        Reservation reservation = reservation(member);
        when(issueRecordService.findOverdueRecords()).thenReturn(List.of(overdueIssue));
        when(reservationService.listReservations()).thenReturn(List.of(reservation));

        mockMvc.perform(get("/issues/overdue").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("OVERDUE")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A Brief History")));

        mockMvc.perform(get("/reservations").with(user("librarian@example.com").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("FULFILLED")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("CANCELLED")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Update")));
    }

    private static User member() {
        User member = new User();
        member.setId(17L);
        member.setFullName("Member name");
        member.setEmail("member@example.com");
        member.setRole(UserRole.MEMBER);
        member.setActive(true);
        return member;
    }

    private static Book book() {
        Book book = new Book();
        book.setId(23L);
        book.setTitle("A Brief History");
        book.setAuthor("A. Reader");
        book.setIsbn("1234567890");
        return book;
    }

    private static IssueRecord issue(User member) {
        IssueRecord issue = new IssueRecord();
        issue.setId(31L);
        issue.setUser(member);
        issue.setBook(book());
        issue.setIssueDate(LocalDate.now().minusDays(7));
        issue.setDueDate(LocalDate.now().plusDays(7));
        issue.setStatus(IssueStatus.ISSUED);
        return issue;
    }

    private static Fine fine(IssueRecord issue) {
        Fine fine = new Fine();
        fine.setId(39L);
        fine.setIssueRecord(issue);
        fine.setAmount(new BigDecimal("12.50"));
        fine.setPaid(false);
        return fine;
    }

    private static Reservation reservation(User member) {
        Reservation reservation = new Reservation();
        reservation.setId(47L);
        reservation.setUser(member);
        reservation.setBook(book());
        reservation.setReservationDate(LocalDateTime.now());
        reservation.setStatus(ReservationStatus.PENDING);
        return reservation;
    }
}
