package com.college.library.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.college.library.controller.view.UserView;
import com.college.library.entity.Fine;
import com.college.library.entity.IssueRecord;
import com.college.library.entity.IssueStatus;
import com.college.library.entity.ReservationStatus;
import com.college.library.entity.User;
import com.college.library.entity.UserRole;
import com.college.library.service.BookService;
import com.college.library.service.FineService;
import com.college.library.service.IssueRecordService;
import com.college.library.service.ReservationService;
import com.college.library.service.UserService;

@Controller
public class HomeController {

    private final UserService userService;
    private final BookService bookService;
    private final IssueRecordService issueRecordService;
    private final FineService fineService;
    private final ReservationService reservationService;

    public HomeController(
            UserService userService,
            BookService bookService,
            IssueRecordService issueRecordService,
            FineService fineService,
            ReservationService reservationService
    ) {
        this.userService = userService;
        this.bookService = bookService;
        this.issueRecordService = issueRecordService;
        this.fineService = fineService;
        this.reservationService = reservationService;
    }

    @GetMapping("/")
    public String home() {
        return "home";
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        User user = userService.getUserByEmail(authentication.getName());
        model.addAttribute("profile", UserView.from(user));
        model.addAttribute("dashboardRole", user.getRole().name());

        if (user.getRole() == UserRole.ADMIN) {
            addAdminDashboard(model);
        } else if (user.getRole() == UserRole.LIBRARIAN) {
            addLibrarianDashboard(model);
        } else {
            addMemberDashboard(user, model);
        }
        return "dashboard";
    }

    private void addAdminDashboard(Model model) {
        List<IssueRecord> overdueRecords = issueRecordService.findOverdueRecords();
        List<IssueRecord> issueRecords = issueRecordService.listIssueRecords();
        List<Fine> fines = fineService.findAllFines();
        model.addAttribute("totalBooks", bookService.listBooks().size());
        model.addAttribute("totalUsers", userService.listUsers().size());
        model.addAttribute("issuedBooks", countActiveIssues(issueRecords));
        model.addAttribute("overdueBooks", overdueRecords.size());
        model.addAttribute("fineCount", fines.size());
        model.addAttribute("unpaidFineCount", fines.stream().filter(fine -> !fine.isPaid()).count());
        model.addAttribute("totalFineAmount", totalAmount(fines));
        model.addAttribute("unpaidFineAmount", totalAmount(
                fines.stream().filter(fine -> !fine.isPaid()).toList()));
    }

    private void addLibrarianDashboard(Model model) {
        List<IssueRecord> overdueRecords = issueRecordService.findOverdueRecords();
        model.addAttribute("totalBooks", bookService.listBooks().size());
        model.addAttribute("issuedBooks", countActiveIssues(issueRecordService.listIssueRecords()));
        model.addAttribute("overdueRecords", overdueRecords);
        model.addAttribute("pendingReservations",
                reservationService.findReservationsByStatus(ReservationStatus.PENDING));
    }

    private void addMemberDashboard(User user, Model model) {
        List<IssueRecord> overdueRecords = issueRecordService.findOverdueRecordsByUser(user.getId());
        List<IssueRecord> ownIssues = issueRecordService.findRecordsByUser(user.getId());
        List<Fine> unpaidFines = fineService.findUnpaidFinesByUser(user.getId());
        model.addAttribute("memberIssues", ownIssues.stream()
                .filter(issue -> issue.getStatus() == IssueStatus.ISSUED
                        || issue.getStatus() == IssueStatus.OVERDUE)
                .toList());
        model.addAttribute("memberOverdueCount", overdueRecords.size());
        model.addAttribute("memberFines", unpaidFines);
        model.addAttribute("memberUnpaidFineAmount", totalAmount(unpaidFines));
        model.addAttribute("memberReservations", reservationService.findReservationsByUser(user.getId()));
    }

    private static long countActiveIssues(List<IssueRecord> issueRecords) {
        return issueRecords.stream()
                .filter(issue -> issue.getStatus() == IssueStatus.ISSUED
                        || issue.getStatus() == IssueStatus.OVERDUE)
                .count();
    }

    private static BigDecimal totalAmount(List<Fine> fines) {
        return fines.stream()
                .map(Fine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
