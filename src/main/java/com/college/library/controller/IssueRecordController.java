package com.college.library.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.college.library.controller.form.IssueRequestForm;
import com.college.library.entity.User;
import com.college.library.service.IssueRecordService;
import com.college.library.service.UserService;

import jakarta.validation.Valid;

@Controller
public class IssueRecordController {

    private final IssueRecordService issueRecordService;
    private final UserService userService;

    public IssueRecordController(IssueRecordService issueRecordService, UserService userService) {
        this.issueRecordService = issueRecordService;
        this.userService = userService;
    }

    @GetMapping("/issues")
    public String listIssues(Authentication authentication, Model model) {
        model.addAttribute("issueRecords", ControllerAuthorization.isStaff(authentication)
                ? issueRecordService.listIssueRecords()
                : issueRecordService.findRecordsByUser(currentUser(authentication).getId()));
        model.addAttribute("issueForm", new IssueRequestForm());
        return "issues/list";
    }

    @GetMapping("/issues/overdue")
    public String listOverdue(Authentication authentication, Model model) {
        model.addAttribute("issueRecords", ControllerAuthorization.isStaff(authentication)
                ? issueRecordService.findOverdueRecords()
                : issueRecordService.findOverdueRecordsByUser(currentUser(authentication).getId()));
        return "issues/overdue";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/issues")
    public String issueBook(
            @Valid @ModelAttribute("issueForm") IssueRequestForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("issueRecords", issueRecordService.listIssueRecords());
            return "issues/list";
        }
        try {
            issueRecordService.issueBook(form.getUserId(), form.getBookId());
            redirectAttributes.addFlashAttribute("success", "Book issued.");
            return "redirect:/issues";
        } catch (IllegalArgumentException | IllegalStateException exception) {
            bindingResult.reject("issue", exception.getMessage());
            model.addAttribute("issueRecords", issueRecordService.listIssueRecords());
            return "issues/list";
        }
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/issues/{id}/return")
    public String returnBook(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            issueRecordService.returnBook(id);
            redirectAttributes.addFlashAttribute("success", "Book returned.");
        } catch (IllegalStateException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/issues";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/issues/{id}/renew")
    public String renewIssue(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            issueRecordService.renewIssue(id);
            redirectAttributes.addFlashAttribute("success", "Issue renewed.");
        } catch (IllegalStateException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/issues";
    }

    private User currentUser(Authentication authentication) {
        return userService.getUserByEmail(authentication.getName());
    }
}
