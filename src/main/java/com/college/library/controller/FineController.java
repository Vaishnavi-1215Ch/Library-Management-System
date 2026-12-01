package com.college.library.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.college.library.service.FineService;
import com.college.library.service.UserService;

@Controller
public class FineController {

    private final FineService fineService;
    private final UserService userService;

    public FineController(FineService fineService, UserService userService) {
        this.fineService = fineService;
        this.userService = userService;
    }

    @GetMapping("/fines")
    public String listFines(Authentication authentication, Model model) {
        model.addAttribute("fines", ControllerAuthorization.isStaff(authentication)
                ? fineService.findAllFines()
                : fineService.findFinesByUser(userService.getUserByEmail(authentication.getName()).getId()));
        model.addAttribute("unpaidView", false);
        return "fines/list";
    }

    @GetMapping("/fines/unpaid")
    public String listUnpaidFines(Authentication authentication, Model model) {
        model.addAttribute("fines", ControllerAuthorization.isStaff(authentication)
                ? fineService.findUnpaidFines()
                : fineService.findUnpaidFinesByUser(
                        userService.getUserByEmail(authentication.getName()).getId()));
        model.addAttribute("unpaidView", true);
        return "fines/list";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @PostMapping("/fines/{id}/paid")
    public String markPaid(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            fineService.markFineAsPaid(id);
            redirectAttributes.addFlashAttribute("success", "Fine marked as paid.");
        } catch (IllegalStateException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/fines";
    }
}
